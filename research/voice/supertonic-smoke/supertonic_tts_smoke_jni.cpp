/**
 * Isolated Supertonic-3 TTS-only Android arm64 JNI smoke adapter (research branch only).
 *
 * Proves:
 * 1. Complete link closure of `speech_core::LiteRTSupertonicTts` + `TTSInterface` + Ooura de-esser
 *    against `libLiteRt.so` 2.3.2 (`ANDROID` / `arm64-v8a` / API 24) with zero ONNX Runtime / curl.
 * 2. Synchronous Float32 PCM copy into JNI `jfloatArray` inside the calling callback (zero raw
 *    native pointer escape).
 * 3. Pre-entry cancellation safety via `SupertonicCancelGate` + patched monotonic `cancel_epoch_`.
 */

#include <android/log.h>
#include <jni.h>

#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>

#include "speech_core/models/litert_supertonic_tts.h"
#include "supertonic_cancel_gate.h"
#include "supertonic_handle_registry.h"

namespace {

constexpr const char* kTag = "OgSupertonicSmoke";

struct SmokeHandle {
  std::unique_ptr<speech_core::LiteRTSupertonicTts> tts;
  ogam::research::SupertonicCancelGate gate;
  std::mutex synth_mutex;
  std::mutex request_mutex;
  bool closed = false;  // guarded by request_mutex
};

ogam::research::SmokeHandleRegistry<SmokeHandle>& handle_registry() {
  static ogam::research::SmokeHandleRegistry<SmokeHandle> registry;
  return registry;
}

jstring throw_illegal_state(JNIEnv* env, const char* msg) {
  jclass cls = env->FindClass("java/lang/IllegalStateException");
  if (cls) env->ThrowNew(cls, msg);
  return nullptr;
}

std::string to_std_string(JNIEnv* env, jstring value) {
  if (!value) return {};
  const char* chars = env->GetStringUTFChars(value, nullptr);
  if (!chars) return {};
  std::string out(chars);
  env->ReleaseStringUTFChars(value, chars);
  return out;
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_ai_offgridmobile_voice_research_SupertonicSmokeBridge_nativeCreate(
    JNIEnv* env,
    jclass /*clazz*/,
    jstring duration_path,
    jstring text_encoder_path,
    jstring vector_estimator_path,
    jstring vocoder_path,
    jstring tokenizer_dir,
    jstring voice_styles_dir,
    jboolean hw_accel) {
  try {
    auto handle = std::make_shared<SmokeHandle>();
    handle->tts = std::make_unique<speech_core::LiteRTSupertonicTts>(
        to_std_string(env, duration_path),
        to_std_string(env, text_encoder_path),
        to_std_string(env, vector_estimator_path),
        to_std_string(env, vocoder_path),
        to_std_string(env, tokenizer_dir),
        to_std_string(env, voice_styles_dir),
        hw_accel == JNI_TRUE);
    const auto id = handle_registry().insert(std::move(handle));
    return static_cast<jlong>(id);
  } catch (const std::exception& e) {
    __android_log_print(ANDROID_LOG_ERROR, kTag, "nativeCreate failed: %s", e.what());
    throw_illegal_state(env, e.what());
    return 0;
  }
}

JNIEXPORT void JNICALL
Java_ai_offgridmobile_voice_research_SupertonicSmokeBridge_nativeDestroy(
    JNIEnv* /*env*/,
    jclass /*clazz*/,
    jlong handle_ptr) {
  if (!handle_ptr) return;
  auto handle = handle_registry().erase(static_cast<uint64_t>(handle_ptr));
  if (!handle) return;
  {
    std::lock_guard<std::mutex> lock(handle->request_mutex);
    handle->closed = true;
    handle->gate.cancel_all();
    if (handle->tts) handle->tts->cancel();
  }
  // In-flight JNI calls retain a strong shared_ptr; their final release controls destruction.
}

JNIEXPORT jlong JNICALL
Java_ai_offgridmobile_voice_research_SupertonicSmokeBridge_nativeBeginRequest(
    JNIEnv* /*env*/,
    jclass /*clazz*/,
    jlong handle_ptr) {
  if (!handle_ptr) return 0;
  auto handle = handle_registry().acquire(static_cast<uint64_t>(handle_ptr));
  if (!handle) return 0;
  std::lock_guard<std::mutex> lock(handle->request_mutex);
  if (handle->closed) return 0;
  // A new generation supersedes any previous synthesis, not merely its callbacks.
  // Cancel the engine epoch before publishing the new token so queued/in-flight work
  // cannot continue consuming CPU behind the new request.
  handle->gate.cancel_all();
  handle->tts->cancel();
  return static_cast<jlong>(handle->gate.begin_request());
}

JNIEXPORT void JNICALL
Java_ai_offgridmobile_voice_research_SupertonicSmokeBridge_nativeCancelGeneration(
    JNIEnv* /*env*/,
    jclass /*clazz*/,
    jlong handle_ptr,
    jlong generation) {
  if (!handle_ptr) return;
  auto handle = handle_registry().acquire(static_cast<uint64_t>(handle_ptr));
  if (!handle) return;
  std::lock_guard<std::mutex> lock(handle->request_mutex);
  if (handle->closed) return;
  const uint64_t gen = static_cast<uint64_t>(generation);
  // A stale generation must not cancel a newer request TTS epoch.
  if (!handle->gate.is_cancelled(gen)) {
    handle->gate.cancel(gen);
    handle->tts->cancel();
  }
}

JNIEXPORT void JNICALL
Java_ai_offgridmobile_voice_research_SupertonicSmokeBridge_nativeSynthesize(
    JNIEnv* env,
    jclass /*clazz*/,
    jlong handle_ptr,
    jlong generation,
    jstring text,
    jstring language,
    jobject callback) {
  if (!handle_ptr || !callback) return;
  auto handle = handle_registry().acquire(static_cast<uint64_t>(handle_ptr));
  if (!handle) return;
  const uint64_t gen = static_cast<uint64_t>(generation);

  // Serialize epoch capture with begin/cancel/destroy. An acquired call cannot start
  // after destruction has closed the handle.
  uint64_t epoch = 0;
  {
    std::lock_guard<std::mutex> request_lock(handle->request_mutex);
    if (handle->closed || handle->gate.is_cancelled(gen)) return;
    epoch = handle->tts->begin_synthesis_epoch();
  }
  // Capture the engine epoch before waiting on synth_mutex: cancellation while queued
  // advances the epoch and makes this request stale before it can synthesize.
  std::lock_guard<std::mutex> lock(handle->synth_mutex);
  if (handle->gate.is_cancelled(gen)) return;

  jclass cb_class = env->GetObjectClass(callback);
  jmethodID on_chunk_mid = cb_class ? env->GetMethodID(cb_class, "onPcmChunk", "([FZ)V") : nullptr;
  if (!on_chunk_mid) {
    throw_illegal_state(env, "Callback must expose void onPcmChunk(float[], boolean)");
    return;
  }

  const std::string text_utf8 = to_std_string(env, text);
  const std::string lang_utf8 = to_std_string(env, language);

  try {
    handle->tts->synthesize_with_epoch(
        epoch,
        text_utf8,
        lang_utf8,
        [&](const float* samples, size_t length, bool is_final) {
          if (handle->gate.is_cancelled(gen) || !samples || length == 0) {
            return;
          }
          const jsize n = static_cast<jsize>(length);
          jfloatArray arr = env->NewFloatArray(n);
          if (!arr) {
            // Preserve a pending JVM exception (for example OutOfMemoryError) and
            // unwind native synthesis immediately instead of continuing callbacks.
            throw std::runtime_error("Unable to allocate PCM callback array");
          }
          // Synchronous copy before returning: raw `samples` pointer never escapes callback.
          env->SetFloatArrayRegion(arr, 0, n, samples);
          if (!env->ExceptionCheck()) {
            env->CallVoidMethod(callback, on_chunk_mid, arr, is_final ? JNI_TRUE : JNI_FALSE);
          }
          env->DeleteLocalRef(arr);
          if (env->ExceptionCheck()) {
            // Do not call Java again while an exception is pending. The outer
            // handler preserves the original Java exception instead of masking it.
            throw std::runtime_error("Java PCM callback failed");
          }
        });
  } catch (const std::exception& e) {
    __android_log_print(ANDROID_LOG_ERROR, kTag, "nativeSynthesize failed: %s", e.what());
    if (!env->ExceptionCheck()) {
      throw_illegal_state(env, e.what());
    }
  }
  handle->gate.finish(gen);
}

}  // extern "C"
