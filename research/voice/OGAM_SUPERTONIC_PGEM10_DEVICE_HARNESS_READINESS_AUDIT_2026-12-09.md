# Supertonic-3 PGEM10 Device Harness Readiness Audit

Date: 2026-12-09  
Repository: `sokfrut-tech/OGAM`  
Research branch: `docs/research-breeno-coloros-2026-11-22`  
PR: `#2` (Draft; do not merge)  
Target: OPPO Find X6 Pro PGEM10 / SM8550 / Android 16 / ColorOS 16.0.5

## 1. Verified baseline carried forward

The independent LiteRT verification is recorded in `OGAM_LITERT_232_AAR_HASH_AND_ELF_VERIFICATION_2026-12-09.md`:

- Google Maven `com.google.ai.edge.litert:litert:2.3.2` AAR: 7,640,090 bytes; SHA-256 `4d1f26b47f89e501940cbfb6e165faf3e600a7213af02e9816d39a49614bf702`, matching the official sidecar.
- `jni/arm64-v8a/libLiteRt.so`: 5,629,696 bytes; SHA-256 `6acacb3cb6b96b5a4f23b45d7bb8df2b305458ec894d62f646224b73d180dbd5`.
- ELF64 AArch64, SONAME `libLiteRt.so`, three 16 KB-aligned PT_LOAD segments, no ONNX Runtime or libcurl dependency, 702 defined exported symbols (435 LiteRt-prefixed).
- AAR includes LICENSE and THIRD_PARTY_NOTICE.txt; preserve both if redistributing extracted runtime binaries.
- The isolated smoke library was cross-compiled for Android API 24 / arm64-v8a with NDK r27d. The source closure includes Supertonic, tokenizer, text chunker, TTSInterface post-processing and Ooura de-esser; no ONNX Runtime or libcurl.
- The cancellation epoch patch and host C++ race tests are documented in `supertonic-smoke/README.md`.

These facts close artifact provenance and isolated native compile/link gates. They do not prove that the Supertonic model weights load or synthesize on PGEM10.

## 2. Device-launchability gap found in source-tree review

The current `research/voice/supertonic-smoke/` tree contains CMake, native JNI C++, a cancellation gate, a C++ host race test, and the cancellation patch. It does **not** contain a Kotlin/Java `SupertonicSmokeBridge` class, an Android manifest, an Android application module/Gradle wrapper, or an installable smoke APK.

The native JNI exports are named for `ai_offgridmobile_voice_research_SupertonicSmokeBridge`. A successful shared-library cross-build therefore proves compile/link and exported JNI symbols, but it does not by itself prove that Android can load the library, resolve the native methods, provide model paths, or execute inference.

**Required next artifact:** a minimal research-only Android smoke app (not production `android/app/`) with:
- Kotlin bridge matching every JNI signature exactly;
- a minimal manifest and arm64-only build target, API 24+;
- safe app-private model/voice asset installation and path validation;
- explicit user-triggered load / synthesize / cancel / unload controls;
- structured log output with runtime version, selected execution provider, model file hashes, sample rate, output sample count and error details;
- no microphone permission, AudioRecord, AudioTrack, network access, or automatic background service.

The first on-device run should use CPU only. Do not add Qualcomm NPU packages or infer NPU execution from LiteRT linkage.

## 3. JNI handle lifetime issue to resolve before device execution

Source review of `supertonic_tts_smoke_jni.cpp` found a native handle-lifetime race that is not covered by the standalone `SupertonicCancelGate` host test:

- `nativeSynthesize`, `nativeBeginRequest`, and `nativeCancelGeneration` dereference the raw `shared_ptr<SmokeHandle>*` stored in `handle_ptr`.
- `nativeDestroy` cancels through that pointer and then deletes the holder.
- If a bridge calls one of the other JNI methods concurrently with `nativeDestroy`, a method may dereference the holder while it is being deleted. Copying the shared_ptr protects the SmokeHandle only after the copy succeeds; it does not make concurrent access to the holder itself safe.

This is a source-level concurrency risk, not a reproduced device crash. The current native adapter has no checked Kotlin wrapper in the repository to establish a serialized Java-side lifecycle contract.

**Required correction before exposing the JNI adapter to a device test:** use a synchronized native handle registry or another explicit acquire/release lifetime protocol so every JNI entry obtains a strong handle reference while destruction atomically closes the handle and prevents new acquisitions. Ensure in-flight operations are cancelled and joined/released before destroying the TTS object. Add native tests that race synthesize/begin/cancel against destroy and verify no use-after-free under ASan/TSan. Do not rely only on a Kotlin comment or caller convention.

Also validate cancellation semantics for simultaneous requests: the current `SmokeHandle` contains one TTS instance and a `synth_mutex`; the bridge must serialize model calls and must not let a stale cancel token cancel a newer generation. The generation gate tests cover token isolation, but they do not prove the full JNI object lifetime.

## 4. PGEM10 benchmark protocol after the harness gate closes

Use the existing `JARVIS_RUSSIAN_AUDIO_EVALUATION_CORPUS_V1_2026-11-22.md`; do not invent a second corpus. Preserve identical input text, voice, speed and step count across repeats.

### Before the first inference
- Record exact Android build, ColorOS build, battery percentage, ambient/device thermal state, free memory and storage.
- Verify model-card/license provenance and SHA-256 for all four Supertonic graph files, tokenizer assets and voice-style files.
- Keep the phone offline during the local inference test; the smoke app must not request network permissions.
- Record LiteRT runtime SHA-256 and the actual backend selected. Start CPU-only; any NPU experiment is a separate later track.

### Initial CPU smoke and measurements
- First perform one short sentence load/synthesis/unload smoke, then the corpus.
- At least 3 cold and 5 warm runs for each selected fixed utterance; retain failures and outliers.
- Record cold model load, warm load, TTFA (first non-silent PCM), synthesis wall time, generated audio duration, RTF, chunk count and chunk cadence, output sample rate, peak PSS/RSS, CPU utilization, thermal status and battery delta.
- Capture logcat errors and native crash output. Do not retain personal voice recordings; this is TTS output evaluation.
- Listener-score intelligibility, naturalness, Russian stress/homographs, numbers/dates/units, technical vocabulary, prosody and voice consistency on a 1–5 scale.
- Repeat after thermal soak to detect sustained slowdown or memory instability.

### Acceptance boundary
A smoke success means only that the pinned model can load and synthesize a small test on this specific handset. Production selection requires repeatable corpus quality, median/p95 performance, stable memory/thermal behavior, correct cancellation, license review, and comparison against at least one alternative on the same handset.

## 5. Status

| Gate | Status |
|---|---|
| LiteRT 2.3.2 AAR/hash/ELF/provenance | CLOSED / independently re-verified |
| Isolated NDK r27d arm64 compile/link | CLOSED / documented |
| Host cancellation gate stress + sanitizers | CLOSED / documented |
| Installable Android smoke app / Kotlin bridge | OPEN / NOT PRESENT IN RESEARCH TREE |
| JNI handle lifetime race | OPEN / SOURCE REVIEW FINDING |
| Supertonic-3 weights and voice assets pinned by hash for device run | OPEN / verify before packaging |
| Physical PGEM10 inference and Russian corpus benchmark | OPEN / NOT TESTED |
| Production `android/app/` integration | BLOCKED BY POLICY UNTIL DEVICE EVIDENCE AND USER APPROVAL |

No production app source, Gradle dependency, manifest, permissions, microphone/audio ownership, or voice routing was changed by this audit. No PR was merged.


## 6. Follow-up implementation — JNI registry mitigation (2026-12-09)

The raw-pointer holder issue identified in section 3 has been addressed in the research branch at source level:

- New `supertonic_handle_registry.h` maps opaque integer IDs to strong `shared_ptr<SmokeHandle>` values under a mutex. JNI entry points acquire their own strong reference; destroy erases the registry entry before closing/cancelling the handle.
- `SmokeHandle` now has a request lifecycle mutex and a closed state. Begin, cancel and destroy are serialized. A stale generation cancel is ignored and cannot advance/cancel the TTS epoch of a newer generation.
- `nativeSynthesize` acquires a strong reference and checks closed/generation state while capturing the engine epoch. In-flight calls keep the object alive after registry erase until their final shared reference is released.
- Added deterministic and concurrent registry host tests and wired them into CMake host-test mode.
- Added an ASan/UBSan GitHub Actions workflow for both cancellation and handle-registry host tests.

This is a source-level mitigation, not yet a closed verification gate. It must pass on the latest PR head; native Android JNI integration still needs a compile/link run after this change, and the Kotlin bridge/APK is still absent. The device harness remains non-launchable until the Android smoke app is implemented. PGEM10 model execution remains NOT TESTED.


## 7. JNI callback failure handling and refreshed Android native build (2026-12-09)

- JNI chunk delivery now checks for pending Java exceptions after PCM array allocation/copy and after `onPcmChunk`. Allocation or callback failure unwinds native synthesis; a pending JVM exception is preserved rather than masked by a second `IllegalStateException`.
- `supertonic_cancel_gate.h` explicitly includes `<cstddef>` for its public `size_t` callback signature.
- The ARM64 LiteRT smoke workflow is now pull-request-triggered for changes under the isolated harness and workflow, not only manual dispatch.
- The workflow's host phase uses CTest to execute both cancellation and handle-registry suites.
- Fresh run [48300072476](https://github.com/sokfrut-tech/OGAM/actions/runs/48300072476) completed SUCCESS on commit `a1165c988dfe02cb962c8a6450c0e82200b11ca1`. Every job step passed: host cancellation test, Google Maven AAR/hash verification, pinned speech-core + utf8proc checkout and patch application, Android API 24 arm64-v8a cross-compile/link, ELF architecture/DT_NEEDED inspection, and artifact upload.
- Fresh ASan/UBSan host registry/cancellation run [48300072443](https://github.com/sokfrut-tech/OGAM/actions/runs/48300072443) completed SUCCESS on the same commit.
- Current PR #2 head at the time of this audit is later than the tested commit due to documentation-only follow-ups. No native source changed after `a1165c9` in those later commits.

### Additional ELF assertions added after the successful run

The workflow now also explicitly checks all three `PT_LOAD` segments have `0x4000` alignment and verifies exactly five JNI native entry points are exported. These new assertions are pending a fresh Actions run and must not be described as passed yet.


## 8. Final refreshed native verification — 2026-12-09

The first attempt at the new JNI export assertion failed because the hosted runner did not expose `llvm-nm` on PATH. This was an environment/tool-discovery issue, not a native compile failure. The workflow now resolves `llvm-nm` from the installed Android NDK toolchain explicitly.

Fresh run [48300819170](https://github.com/sokfrut-tech/OGAM/actions/runs/48300819170) completed SUCCESS on commit `931791c55aa2b0758a4b461154d3eeb1892b6c7a`. All stages passed:
- generation cancellation host test;
- exact Google Maven LiteRT 2.3.2 AAR, native library and notice hash checks;
- pinned speech-core and utf8proc checkout plus cancellation patch application;
- Android API 24 / arm64-v8a JNI cross-compile and link;
- ELF AArch64 verification;
- no ONNX Runtime / libcurl dynamic dependency;
- all three PT_LOAD segments explicitly asserted at 16 KB alignment;
- exactly five JNI native entry points asserted in the exported symbol table;
- evidence artifact uploaded.

The separate ASan/UBSan handle-registry workflow [48300819190](https://github.com/sokfrut-tech/OGAM/actions/runs/48300819190) also completed SUCCESS on the same commit.

The subsequent commit `c18958e5...` only updated this audit document. Thus the source and workflow changes under test are the same as the current PR head's implementation, with documentation appended afterwards.

**Status update:** native harness build, link, ELF checks and host concurrency tests are now VERIFIED in GitHub Actions. This does not create an installable Android app or prove runtime operation on PGEM10. Kotlin bridge/APK, real Supertonic weights and device measurements remain open.


## 9. Superseded-generation cancellation verified (2026-12-09)

A further source review found that a new request generation invalidated old callbacks but did not necessarily stop the old ODE computation. The JNI adapter now cancels the previous gate generation and advances the TTS cancellation epoch before publishing a new generation token. This prevents a stale synthesis from continuing to consume CPU while the new request waits on the serialized synthesis mutex.

Fresh verification on commit `8f0d5e9ae7ad9efb1d511d0649583a447d5dd44a`:
- [ARM64 LiteRT 2.3.2 JNI build + ELF assertions — SUCCESS](https://github.com/sokfrut-tech/OGAM/actions/runs/48301380850).
- [ASan/UBSan host cancellation + handle-registry tests — SUCCESS](https://github.com/sokfrut-tech/OGAM/actions/runs/48301380930).

Both workflows ran after the superseded-generation change. The Android native harness remains a research library only; there is still no standalone installable smoke APK, no real Supertonic weights loaded on a phone, and no PGEM10 runtime result.


## 10. Standalone Android smoke APK and lifecycle follow-up (2026-12-09)

The isolated research Android app was implemented and built:
- [Run 48303005047](https://github.com/sokfrut-tech/OGAM/actions/runs/48303005047) passed NDK/API24 arm64 JNI build, Gradle `:app:assembleDebug`, APK native-library packaging checks and AAPT permission checks.
- Artifact ID `16284238446`, ZIP SHA-256 `b36f3e514b9afd5e97d12f13081e9333af6dfcf42b5a450710eaaf6b6a8fcd92`.
- APK packages only arm64-v8a LiteRT 2.3.2 and the isolated Supertonic JNI library; it requests no INTERNET or RECORD_AUDIO permission.
- UI selects an already-extracted model directory, copies it to app-private storage, validates required graph/tokenizer/voice-style filenames, loads CPU models, synthesizes Russian text and reports elapsed time, sample count, peak, RMS and PSS. It currently does not play audio.
- No model files are embedded in APK. The complete model graph/tokenizer/voice-style file hash manifest has not yet been implemented.

A Kotlin lifecycle race was then identified: Activity teardown during background `nativeCreate` could allow a newly created registry handle to be published after `onDestroy`, leaking the native handle. The current branch correction adds a volatile teardown flag and publishes the created handle on the UI thread; if teardown already happened, the new handle is destroyed instead. Worker UI updates are guarded after teardown.

Host ASan/UBSan tests passed on the Kotlin-fix head `177117f0477aef84e68285dc723417f36bfbba00`:
- [Run 48303840574](https://github.com/sokfrut-tech/OGAM/actions/runs/48303840574) — SUCCESS.

Fresh Android NDK/Gradle verification was triggered:
- [Run 48303840354](https://github.com/sokfrut-tech/OGAM/actions/runs/48303840354) — status must be refreshed before calling the Kotlin lifecycle correction verified.
- Standard repository CI [run 48303840469](https://github.com/sokfrut-tech/OGAM/actions/runs/48303840469) was queued at the time of this checkpoint.

**Not verified:** installation or model execution on OPPO PGEM10; model bundle hashes; Russian synthesis quality/latency; memory/thermal/battery; audible playback. The successful APK build is not device acceptance. Production `android/app/` remains unchanged and PR #2 stays Draft.
