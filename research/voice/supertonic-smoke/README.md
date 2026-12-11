# Supertonic-3 Isolated Android ARM64 Smoke Harness (Research Only)

This directory contains the clean isolated native TTS-only prototype requested in `PROJECT_STATE_RECOVERY_HANDOFF_2026-11-23_LITERT_AAR_ADDENDUM.md`:

- **`patches/supertonic-generation-cancel.patch`** — Verified against pinned `soniqo/speech-core@59b9d7902ea62dbbbfb95e139e2bf0e8957f8753` (`git apply --check` & `git apply` passed). Replaces mutable `cancelled_{false}` (which `synthesize()` used to overwrite on entry) with monotonic `cancel_epoch_` (`std::memory_order_seq_cst`), `begin_synthesis_epoch()`, and `synthesize_with_epoch(...)`.
- **`supertonic_cancel_gate.h`** — Header-only C++17 lock-free monotonic generation gate (`std::memory_order_seq_cst` Dekker ordering) and callback filter preventing pre-entry cancel races and stale PCM emission without blocking barge-in on audio writes.
- **`supertonic_tts_smoke_jni.cpp`** — Minimal JNI smoke adapter targeting `LiteRTSupertonicTts` + synchronous `jfloatArray` copy.
- **`supertonic_cancel_race_test.cpp`** — Standalone multithreaded C++17 stress test covering 2,000-iteration entry-barrier Dekker races, ODE early abort, stale callback drop, and generation isolation.
- **`CMakeLists.txt`** — Standalone API 24 / `arm64-v8a` target compiling ONLY the 7-file `Supertonic + TTSInterface + Ooura de-esser` link closure with pinned `utf8proc` (`d7bf128d`) and Google Maven `litert:2.3.2` (`jni/arm64-v8a/libLiteRt.so`), `-Wl,-z,max-page-size=16384` (16 KB `PT_LOAD` alignment), and failing in CI if `libonnxruntime` or `libcurl` enters `DT_NEEDED`.

## Verification boundary (updated 2026-11-23 after local WSL2 + Android NDK r27d run)
- **Host C++ stress test (`WSL2 Ubuntu 26.04`, `g++ 15.2.0`, `cmake 4.2.3`, `ninja 1.13.2`):** `supertonic_cancel_race_test` passed **5/5** consecutive runs (`all 4 stress scenarios passed`), plus **ASan + UBSan** (`detect_leaks=1`) and **ThreadSanitizer (`-fsanitize=thread`)** with 0 errors and 0 data races.
- **Google Maven `litert:2.3.2` AAR & notice verification:** Verified `litert-2.3.2.aar` (`7,640,090` B, `4d1f26b4...`), `jni/arm64-v8a/libLiteRt.so` (`5,629,696` B, `6acacb3c...`, `0x4000` LOAD alignment), `LICENSE` (`13,575` B, `71c6915d...`), `THIRD_PARTY_NOTICE.txt` (`1,960,672` B, `db6e1ff4b16c11eb01c45f135928527a50a05282739054686793ec70f442f119`), and `minSdkVersion="24"`.
- **Android API 24 `arm64-v8a` cross-build (`Android NDK r27d` / `Clang 18.0.4`, pinned `speech-core@59b9d790` + `utf8proc@d7bf128d`):**
  - `libjarvis_supertonic_smoke.so` compiled and linked cleanly (`6,302,928` B unstripped, SHA-256 `b3c45ff22d1e0392ca488b18142560eeadb0e90b3988111b6ef3e3e2b41d00a7`).
  - `file` / `readelf -h`: `ELF 64-bit LSB shared object, ARM aarch64, for Android 24, built by NDK r27d`.
  - `readelf -d`: `DT_SONAME=libjarvis_supertonic_smoke.so`; `DT_NEEDED=[libLiteRt.so, liblog.so, libm.so, libdl.so, libc.so]` (**zero `onnxruntime`**, **zero `libcurl`**).
  - `readelf -lW`: all 3 `PT_LOAD` segments aligned to **`0x4000` (16 KB)**.
  - `llvm-nm -D --defined-only` / `--undefined-only`: all **5** `Java_ai_offgridmobile_voice_research_SupertonicSmokeBridge_native*` JNI symbols exported; `191` undefined dynamic symbols (`169` `@LIBC`, `20` `LiteRt*@VERS_1.0`, `__android_log_print`, weak `memfd_create` — zero unresolved `speech-core` / `utf8proc` / `ooura` symbols).
- **Still NOT executed (open gate):** On-device `PGEM10` runtime synthesis benchmark with real Supertonic-3 weights & voice styles; **do not** move into production `android/app/` or mark `PGEM10` runtime verified until on-device Russian corpus tests pass.


## JNI handle lifetime hardening (2026-12-09)

- Added `supertonic_handle_registry.h`: JNI receives opaque monotonically allocated IDs, not heap addresses of `shared_ptr` holders. Every JNI entry acquires a strong `shared_ptr` under the registry mutex; destroy erases the ID first so later acquisitions fail.
- Added a request lifecycle mutex and a `closed` state. Begin/cancel/destroy are serialized; a stale generation token cannot call TTS cancel against a newer request. Destroy marks the handle closed and cancels the active engine epoch.
- In-flight JNI calls retain their own strong handle reference after registry erase. The TTS object is destroyed only after the final in-flight reference is released, avoiding concurrent deletion of the holder itself.
- Added `supertonic_handle_registry_test.cpp` for erase/acquire lifetime, concurrent acquire-vs-erase stress, and stale/double destroy. CMake host-test mode now builds both cancellation and registry tests.
- Added `.github/workflows/supertonic-smoke-host-tests.yml` to run both C++17 host suites with AddressSanitizer and UndefinedBehaviorSanitizer.
- **Verification boundary:** this source-level fix is not considered closed until the new workflow passes on the latest PR head. No Kotlin bridge/APK or PGEM10 test exists yet.


## JNI callback failure handling and PR build gate (2026-12-09)

- JNI PCM delivery now checks for pending Java exceptions after array allocation/copy and after invoking `onPcmChunk`. If allocation or the Java callback fails, native synthesis unwinds immediately; the original pending JVM exception is preserved and is not masked by a second `IllegalStateException`.
- `supertonic_cancel_gate.h` now explicitly includes `<cstddef>` for its public `size_t` callback signature.
- The full ARM64 smoke workflow now runs on pull requests that touch the isolated harness or its workflow, in addition to manual dispatch. Host race tests are run through CTest so both cancellation and registry suites are exercised before the Android NDK compile/link stage.
- **Pending evidence:** the newly-triggered PR run must pass on the final updated head. The prior successful ASan/UBSan run did not include these JNI callback edits or the latest NDK workflow changes.


## Superseded-request cancellation (2026-12-09)

- `nativeBeginRequest` now calls `gate.cancel_all()` and `tts->cancel()` while holding the request lifecycle mutex before publishing the next generation token.
- This closes a resource-use gap: invalidating stale callback generations alone would drop their PCM callbacks but could leave the old ODE synthesis consuming CPU while the new request waits on `synth_mutex`. The new path advances the model cancellation epoch as well.
- The change is isolated to the research JNI adapter. It requires the fresh ARM64 workflow and host concurrency checks now triggered by PR changes; it is not yet included in the previous passing build evidence.


The superseded-request cancellation change is now verified:
- ARM64/API24 NDK build, AAR/hash verification, ELF 16 KB alignment and JNI exports: [run 48301380850](https://github.com/sokfrut-tech/OGAM/actions/runs/48301380850) — SUCCESS.
- ASan/UBSan cancellation and handle-registry host tests: [run 48301380930](https://github.com/sokfrut-tech/OGAM/actions/runs/48301380930) — SUCCESS.


## Standalone offline Android smoke APK (2026-12-09)

A separate Android application project now lives under `android-app/`. It does not include or modify the production OGAM Android app.

- `android-app/app/src/main/java/ai/offgridmobile/voice/research/SupertonicSmokeBridge.java` exposes the exact static JNI methods expected by `supertonic_tts_smoke_jni.cpp`.
- `MainActivity.kt` provides a minimal Russian UI: choose an already-extracted model directory, copy it into app-private storage, validate the four LiteRT graphs + tokenizer + voice-style folder, load on CPU, synthesize Russian text, cancel, and unload.
- The smoke UI records sample count, peak, RMS, elapsed time and process PSS. It does not play audio; this first APK validates model load and PCM generation only.
- The manifest requests no INTERNET, RECORD_AUDIO, foreground-service, or background permissions. It has no network client, microphone capture, service or wake-word listener.
- Native libraries are packaged only for `arm64-v8a`: verified `libLiteRt.so` 2.3.2 and the isolated `libjarvis_supertonic_smoke.so`.
- The APK workflow checks both native libraries are packaged and rejects INTERNET / RECORD_AUDIO permissions.

### Model folder contract

Select an extracted directory containing exactly one each of:
- `duration_predictor.tflite`
- `text_encoder.tflite`
- `vector_estimator.tflite`
- `vocoder.tflite`

It must also contain exactly one `config.json`, one tokenizer directory with `unicode_indexer.json` + `tts.json`, and one voice-style directory containing all ten files `F1`–`F5` and `M1`–`M5`. Duplicate required graphs/config/voice files or incomplete voice-style sets are rejected. Optional `vector_estimator_L<N>.tflite` / `vocoder_L<N>.tflite` bucket siblings are preserved by the folder copy and discovered by the native backend.

The standalone app now validates this full **structural** asset contract in `ModelAssetLayout`, with JVM unit tests for complete bundles, missing voice styles, duplicate graphs and missing config. Folder replacement uses a staging directory and renames the previous valid folder to a rollback backup before promoting the new copy; if promotion fails, it attempts to restore the previous folder.

**Important:** structural validation is not cryptographic model authentication. The complete pinned export SHA-256 manifest is still missing, so the app must not describe a selected folder as trusted or production-approved.

The selected directory is copied byte-for-byte into the app's private files directory before loading; ensure sufficient free storage for a second copy. No model weights are embedded in the APK.

### Verification status

- Kotlin/Java app compilation and APK packaging: **PENDING fresh PR Actions run**.
- Native library compile/link + ELF checks and C++ host concurrency suites: verified separately as recorded above.
- Installing the APK, loading actual model weights, Russian synthesis on physical OPPO PGEM10, audio quality, latency, memory and thermal behavior: **NOT TESTED**.
- Do not copy any of this project into production `android/app/` and do not merge PR #2 without explicit approval.


## Android smoke APK build verified (2026-12-09)

The first standalone APK build has completed successfully:
- [Research Supertonic LiteRT ARM64 Smoke run 48303005047](https://github.com/sokfrut-tech/OGAM/actions/runs/48303005047) — SUCCESS on PR head `7994add0f09eb5ccc7ae654369881a554350f1d8`.
- Android NDK arm64-v8a/API24 native JNI compile/link succeeded.
- Gradle `:app:assembleDebug` completed with `BUILD SUCCESSFUL`.
- APK packaging checks confirmed `lib/arm64-v8a/libLiteRt.so` and `lib/arm64-v8a/libjarvis_supertonic_smoke.so`.
- AAPT permission inspection rejected neither because the APK requests no `INTERNET` nor `RECORD_AUDIO`.
- Evidence artifact `supertonic-litert232-arm64-smoke-evidence`, ID `16284238446`, ZIP SHA-256 `b36f3e514b9afd5e97d12f13081e9333af6dfcf42b5a450710eaaf6b6a8fcd92`, contains the APK, ELF reports and license notices.

The APK is a real installable debug research artifact, but no model weights are embedded. The app copies a user-selected extracted Supertonic model directory into app-private storage, validates expected filenames/folders, loads CPU graphs, and generates PCM statistics. It **does not play audio** in this first iteration.

### Kotlin lifecycle follow-up

A source review identified a possible handle leak if the Activity is destroyed while native model creation is running. The app now:
- marks Activity teardown explicitly;
- publishes a newly created native handle back to the UI thread;
- destroys the new handle instead if teardown happened before publication;
- guards worker-to-UI status updates after Activity destruction.

This Kotlin lifecycle correction is on the current PR head and is being rechecked by fresh Android build CI. The successful APK run above predates this last lifecycle correction; do not claim that exact APK artifact contains the correction until the new run passes.

### Current boundary

- Android app + JNI compile/package: verified on run 48303005047; latest Kotlin lifecycle correction: pending fresh build.
- Model bundle SHA-256 manifest and per-file verification: not yet implemented.
- Install on physical OPPO PGEM10, load real Supertonic-3 assets, synthesize Russian text: NOT TESTED.
- No audio playback or listening-quality evaluation yet.
- Production `android/app/` unchanged; PR #2 remains Draft and unmerged.


## Model asset provenance gate (2026-12-09)

The current candidate is [Vocabook/Supertonic-3-LiteRT](https://huggingface.co/Vocabook/Supertonic-3-LiteRT), a four-graph FP32 LiteRT export with tokenizer/config and ten voice-style JSON files. Its model card reports fixed T=128/L=64 shapes and an export path from Supertone Supertonic-3 ONNX weights through PyTorch and `litert_torch.convert`.

Important caveat: the model card reports a localized text-encoder parity maximum delta of 0.11 (mean about 0.00025) versus ONNX Runtime. Russian waveform/audio evaluation is therefore required; the model card's numerical parity is not an audio-quality guarantee.

The source model base revision is recorded in `research/voice/OGAM_SUPERTONIC_LITERT_MODEL_ASSET_PROVENANCE_2026-12-09.md`. The converted export repository's immutable revision and exact SHA-256 values for the four graphs, tokenizer/config and voice styles have **not** yet been captured. The app still performs filename/structure checks only. Do not treat a selected directory as authenticated or production-ready until the exact export revision and pinned hashes are independently verified and enforced by the app.


## Latest JNI, host and APK evidence — 2026-12-09

Fresh PR checks on head `53d0ab18974b47231705c66bc582876090e1c79d`:

- [Research Supertonic LiteRT ARM64 Smoke, run 48304464526](https://github.com/sokfrut-tech/OGAM/actions/runs/48304464526) — SUCCESS.
- [Supertonic Smoke Host Concurrency Tests, run 48304464679](https://github.com/sokfrut-tech/OGAM/actions/runs/48304464679) — SUCCESS; both cancellation and handle-registry suites built and ran under ASan/UBSan.
- The ARM64 workflow used the runner's installed Android NDK r30, API 24, and rebuilt the JNI shared library after the handle-registry and Java-callback exception changes. It also compiled and packaged the standalone debug APK with Gradle.
- ELF inspection: AArch64 ELF64; all three `PT_LOAD` segments have `0x4000` alignment; `DT_NEEDED` includes `libLiteRt.so`, `liblog.so`, `libm.so`, `libdl.so`, and `libc.so`; no ONNX Runtime or libcurl dependency; exactly five expected JNI native exports.
- APK: package `ai.offgridmobile.voice.research.smoke`, version `0.1.0`, min SDK 24, target SDK 35, native ABI `arm64-v8a` only. AAPT inspection confirms no INTERNET or RECORD_AUDIO permission.
- Downloadable Actions evidence artifact: [supertonic-litert232-arm64-smoke-evidence](https://github.com/sokfrut-tech/OGAM/actions/runs/48304464526), artifact ID `16285289897`, ZIP SHA-256 `405e19a50483eb0c6b5f63670a950e18b24e48062dfdeae59977fccf831fa14a`, expiry 2026-12-23.
- APK SHA-256 extracted from that artifact: `090ea24a89bec2c3da7360704b6e74975513b2f396648d953f34af68cbcf6175`.

### Evidence boundary

This closes the CI compile/package gate for the current isolated research harness, not device runtime validation. The APK contains native libraries but **does not contain model weights**. The app expects the user to select an extracted model directory, copies it into app-private storage, and checks file/folder structure; it does not yet authenticate a pinned immutable model export revision or enforce per-file SHA-256 hashes. No evidence yet of APK installation, successful model loading, Russian synthesis, audio playback/quality, latency, memory, or thermal behavior on the physical OPPO PGEM10. Production app remains unchanged; PR #2 remains Draft and unmerged.


### Rebuilt APK evidence after documentation checkpoint

A fresh workflow run after the latest research-branch checkpoint also passed:
- [Research Supertonic LiteRT ARM64 Smoke run 48305608417](https://github.com/sokfrut-tech/OGAM/actions/runs/48305608417) — SUCCESS on head `f0f670a43bee13e7ece9a43e3fe4ad2dc5c81312`.
- Artifact ID `16285806676`, digest `sha256:455666f02a11999af21ddc8cce10175fdbaae3c0d709d0b54e6a8d37735730f3`, expiry 2026-12-23.
- APK SHA-256: `38efda5c250b2d05367ee838a53c2b63e4aa7882c80e3834c10d85a49c45e262`.
- Re-inspection of the downloaded artifact confirms the NDK r30 AArch64/API24 shared library, three 16-KB-aligned LOAD segments, and no INTERNET / RECORD_AUDIO permission in the APK.

The CI build and package evidence is now repeated on the updated documentation head. This remains build/package verification only; the physical PGEM10 runtime gate is still open.


## Latest PR-head verification and repository CI baseline — 2026-12-09

Latest research PR head: `7e47b3aa390715b7fea9f7cd6c11a1eedd8b474c`.

- [Research Supertonic LiteRT ARM64 Smoke #48306663905](https://github.com/sokfrut-tech/OGAM/actions/runs/48306663905) — SUCCESS on the exact latest PR head.
- [Supertonic Smoke Host Concurrency Tests #48306663926](https://github.com/sokfrut-tech/OGAM/actions/runs/48306663926) — SUCCESS on the exact latest PR head.
- The ARM64 evidence artifact is `supertonic-litert232-arm64-smoke-evidence`, ID `16286436075`, digest `sha256:2dfcf71ff349da957ed46c7d7e4e86b6c3224b8ae5ee59562464065b3c0d2eb9`, expires 2026-12-23.
- [Full OGAM monorepo CI #48306663971](https://github.com/sokfrut-tech/OGAM/actions/runs/48306663971) — FAILURE. It is not a regression introduced by this research PR: the base `main` head `4095ecb39c8614f4cc8c3ab85b3f7733741e244d` already failed its push CI in run [#45643808922](https://github.com/sokfrut-tech/OGAM/actions/runs/45643808922) on 2026-11-25 with the same missing `@offgrid/models` alias and unavailable `pro/ui/SyncScreen/ReceivingSection` module. The latest PR run shows the same broad failure class plus pre-existing TypeScript/dependency-cruiser/knip and coverage gates.
- The latest PR CI's Android tests job passed. The research-specific NDK/APK and ASan/UBSan host workflows passed. Do not describe the overall repository CI as green.

### Current technical boundary

- PR #2 remains Draft, open and unmerged. Main and production `android/app/` remain untouched.
- NDK ARM64 JNI build, 16 KB ELF segment alignment, native export/dependency checks, APK compile/package and host concurrency checks are verified in CI.
- The APK is an offline CPU-only research harness without bundled model weights, microphone/network permissions or audio playback.
- Physical OPPO PGEM10 installation, pinned model asset SHA-256 verification, actual model load, Russian synthesis/audio quality, latency, memory and thermal measurements remain NOT TESTED.


## Complete structural asset validation — 2026-12-11

- Added `ModelAssetLayout.kt`: requires exactly one each of the four base graphs and `config.json`, one tokenizer directory with `tts.json` + `unicode_indexer.json`, and exactly one of each ten voice-style JSON files (F1–F5/M1–M5).
- Added JVM unit tests for valid bundle acceptance, missing voice-style rejection, duplicate required graph rejection, and missing config rejection.
- Model folder replacement now stages and validates the incoming tree first, preserves the existing folder as a rollback backup, then promotes the staged folder. A failed promotion attempts to restore the prior folder.
- The ARM64 workflow now runs `:app:testDebugUnitTest` before `:app:assembleDebug`.
- This remains structure validation only; no trusted SHA-256 allowlist is embedded yet. Physical PGEM10 model load/synthesis remains NOT TESTED.


### Verification result for structural validation — 2026-12-11

On exact PR head `761f8b4c9b62fb1a2ad7a65fc029a5f50e9dc5a6`:
- [ARM64 + JVM tests + APK build #48719901879](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901879) — SUCCESS. The `:app:testDebugUnitTest` task and `:app:assembleDebug` both completed successfully.
- [Host cancellation/registry ASan+UBSan #48719901991](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901991) — SUCCESS.
- Evidence artifact ID `16488908141`, digest `sha256:074b5e9fb38396e3109b02c173cb80859fffa1d2b6c98d1147d8d878679040b7`, expires 2026-12-25.

The test task covers four JVM tests in `ModelAssetLayoutTest`. The APK is built and packaged but has not been installed or executed on the physical PGEM10. Structural validation must not be confused with trusted model-byte authentication; the full pinned SHA-256 manifest remains outstanding.
