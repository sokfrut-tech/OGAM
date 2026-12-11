# OGAM recovery handoff addendum — LiteRT AAR acquisition
Date: 2026-11-23
Repository: sokfrut-tech/OGAM
Branch: docs/research-breeno-coloros-2026-11-22
Parent handoff: research/PROJECT_STATE_RECOVERY_HANDOFF_2026-11-23.md

## New work recorded
- Added `research/voice/OGAM_LITERT_232_AAR_ACQUISITION_AND_HASH_GATE_2026-11-23.md`.
- Official Google C++ codelab confirms Google Maven AAR acquisition and extraction of `jni/arm64-v8a/libLiteRt.so`.
- Official LiteRT docs confirm 2.3.2 current release and Android API24 / NDK r26a baseline.
- Re-attempted exact AAR acquisition in this environment. Web open was inaccessible and container DNS resolution failed. No bytes, checksums, ELF metadata or notices were captured.
- No checksum was guessed; no mirror/wheel was substituted.
- No OGAM app source, Gradle dependency, native CMake target, APK or workflow was changed/created.

## Evidence state (updated after direct Google Maven download & ELF/ABI inspection)
| Gate | State |
|---|---|
| Version/publication and Android baseline | CONFIRMED (`litert:2.3.2`, manifest `minSdkVersion="24"`) |
| AAR path and arm64 member path | CONFIRMED (`jni/arm64-v8a/libLiteRt.so`, `5,629,696` bytes) |
| Exact AAR / .so hashes and ELF audit | **CLOSED** (`OGAM_LITERT_232_BINARY_PROVENANCE_AND_ABI_AUDIT_2026-11-23.md`: AAR `4d1f26b4...`, `.so` `6acacb3c...`, `EM_AARCH64`, NDK-only `DT_NEEDED`, 21/21 Supertonic C symbols present in `2.1.5` & `2.3.2`) |
| Exact notice-file bytes | **CLOSED** (`LICENSE` `13,575` B `71c6915d...`, `THIRD_PARTY_NOTICE.txt` `1,960,672` B `db6e1ff4...`) |
| Speech-core interface link closure | **CLOSED** (`TTSInterface::synthesize_with_options` pulls `offline_spectral_de_esser.cpp` + `ooura_fft_engine.cpp` + `fft4g.cpp`; `utf8proc v2.11.0` = `d7bf128df773c2a1a7242eb80e51e91a769fc985`) |
| Native compile/link | **CLOSED IN WSL2 + NDK r27d** (`libjarvis_supertonic_smoke.so`, `6,302,928` B unstripped, SHA-256 `b3c45ff2...`, `EM_AARCH64`, Android API 24, `0x4000` 16 KB `PT_LOAD`, `DT_NEEDED=[libLiteRt.so, liblog.so, libm.so, libdl.so, libc.so]`, 5/5 JNI exports, 20 `LiteRt*@VERS_1.0` imports, zero ORT/curl) |
| Cancellation race fix/tests | **CLOSED ON HOST (`g++ 15.2.0` + TSan/ASan/UBSan)** (`seq_cst` Dekker `cancel_epoch_` patch verified cleanly on `59b9d790` + `SupertonicCancelGate` + `supertonic_cancel_race_test`: 5/5 normal + ASan/UBSan + TSan pass) |
| OPPO PGEM10 device test | NOT RUN (real Supertonic-3 weights on-device smoke & Russian corpus benchmark still open) |

## GitHub Actions observation & local verification update (2026-11-23)
- Repository workflow runs stopped after `2026-11-22T21:38:57Z` (`#45073271250`, `720` total runs) because the `sokfrut-tech` account reached 100% of its GitHub Free Actions compute (`$12.00 / $12.00`) and storage (`0.5 GB / 0.5 GB`) with a `$0.00` spending budget (`Included usage limits reset in 8 days` on December 1, 2026; manual `workflow_dispatch` currently returns `HTTP 422: Actions has been disabled for this repository`).
- Cleanup freed `1,231` old `OGAM` test artifacts (`659.83 MB`), all `260` `OGAM` caches (`9.79 GiB`), and `275` duplicate `Gemeni` APKs (`21.02 GiB`) while preserving all research/factory artifacts. Keep research-only commits tagged `[skip ci]`.
- To unblock without waiting for December 1, host stress tests (`5/5`, ASan+UBSan, TSan) and full Android API 24 `arm64-v8a` cross-compilation/ELF inspection (`Android NDK r27d`) were executed locally in WSL2 `Ubuntu 26.04` (see `research/voice/supertonic-smoke/README.md`), also correcting a two-digit typo in the `THIRD_PARTY_NOTICE.txt` SHA-256 (`db6e1ff4b16c11eb01c45f135928527a50a05282739054686793ec70f442f119`).

## Next safe sequence
1. ~~Download exact Google Maven AAR, verify hashes, notices, and AArch64 ELF `.dynamic` / `.dynsym` symbols~~ → **DONE** in `research/voice/OGAM_LITERT_232_BINARY_PROVENANCE_AND_ABI_AUDIT_2026-11-23.md`.
2. ~~Author verified cancellation-epoch patch (`git apply --check` on `59b9d790`), isolated CMake/JNI smoke harness, C++ race stress test, and manual-only workflow~~ → **DONE** in `research/voice/supertonic-smoke/` + `.github/workflows/research-supertonic-litert-arm64-smoke.yml`.
3. ~~Run `supertonic_cancel_race_test` + NDK `arm64-v8a` cross-compile/link & `readelf`/`llvm-nm` verification~~ → **DONE LOCALLY IN WSL2 + NDK r27d** (`5/5` + ASan/UBSan + TSan; `libjarvis_supertonic_smoke.so` `0x4000` 16 KB aligned, zero ORT/curl). Remaining optional CI check: run `workflow_dispatch` on `Research Supertonic LiteRT ARM64 Smoke` once GitHub Actions resets on December 1, 2026.
4. Next technical milestone before production integration: benchmark the compiled `.so` + `libLiteRt.so` `2.3.2` with real Supertonic-3 weights on `PGEM10` (CPU first, then evaluate Qualcomm NPU `SM8550` / HTP v73 separately).
5. Keep all changes in the research branch and PR #2 Draft. Do not merge or modify production app code.

## Repository state after this addendum
The research branch head and main branch must be checked from GitHub before any subsequent writes; this addendum is not a production implementation or device validation.


## Continuation checkpoint — 2026-12-09

### Current repository state
- Research branch: `docs/research-breeno-coloros-2026-11-22`.
- PR #2 remains OPEN / DRAFT / NOT MERGED.
- Latest recorded branch head after this checkpoint must be read from PR #2; the preceding verified head was `0eaa9697956316d2f6e0ca2dcc62ca7aaf314fd0`.
- Main is not modified by the research work.

### New source-level JNI lifetime mitigation
The follow-up audit found that a heap-allocated `shared_ptr<SmokeHandle>` holder could be dereferenced concurrently with delete. This is now replaced by:
- `research/voice/supertonic-smoke/supertonic_handle_registry.h`: mutex-protected registry of opaque integer IDs to strong `shared_ptr` values.
- JNI entry points acquire a strong handle reference from the registry; destroy erases the ID first, closes the handle, cancels the active generation and TTS epoch. In-flight operations retain their strong reference until return.
- `request_mutex` and `closed` serialize begin/cancel/destroy. Stale generation cancellation is ignored and cannot cancel a newer TTS request.
- `supertonic_handle_registry_test.cpp` covers erase/acquire lifetime, concurrent acquire-vs-erase and stale/double destroy.
- CMake host mode builds both generation-cancellation and handle-registry tests.
- `.github/workflows/supertonic-smoke-host-tests.yml` runs the host suites with ASan and UBSan.

### Verification
- Host concurrency workflow run `48278825816` completed SUCCESS on source head `a0720b7d18635f0dbdac5847e714286b8f123a7e`.
- The same workflow reran after README-only changes as run `48278902588` and completed SUCCESS on `cd82bf8102158a397b3f585812068724724f3787`.
- The Android/NDK JNI cross-build has NOT yet been rerun with the registry changes.
- The latest overall PR head may include later documentation-only commits; check PR #2 before any further writes.

### Remaining gates — do not overstate
1. The native registry mitigation is host-tested under ASan/UBSan, but the updated JNI translation unit still needs a fresh Android NDK compile/link.
2. There is still no Kotlin `SupertonicSmokeBridge`, Android manifest/application module, or installable research smoke APK.
3. The next implementation step is a minimal standalone research-only Android smoke app, CPU-only, with exact JNI signatures, app-private model path validation, explicit load/synthesize/cancel/unload controls, and structured runtime logs. No microphone, AudioRecord, AudioTrack, network permission, background service or production app changes.
4. Verify hashes for the complete Supertonic-3 graph/tokenizer/voice-style asset set before packaging.
5. Physical OPPO PGEM10 model load, Russian synthesis corpus, performance, memory and thermal measurements remain NOT TESTED.
6. Do not move any Supertonic files into production `android/app/`; do not merge PR #2 without explicit approval.

The 2026-12-09 detailed gate table is in `research/voice/OGAM_SUPERTONIC_PGEM10_DEVICE_HARNESS_READINESS_AUDIT_2026-12-09.md`.


## Verification closure update — 2026-12-09 15:xx local time

- Fresh ARM64 workflow [48300819170](https://github.com/sokfrut-tech/OGAM/actions/runs/48300819170) PASSED on `931791c55aa2b0758a4b461154d3eeb1892b6c7a`, including NDK compile/link, AArch64 ELF, no ORT/curl, 16 KB PT_LOAD assertions, and five JNI exports.
- Fresh ASan/UBSan host concurrency workflow [48300819190](https://github.com/sokfrut-tech/OGAM/actions/runs/48300819190) PASSED on the same commit.
- Current PR #2 head was advanced by audit documentation after that code commit; no native source changed after the verified code head.
- The previous note that the updated JNI translation unit still needed a fresh NDK build is superseded: that build is now VERIFIED.
- Remaining: Kotlin bridge + standalone Android smoke APK, real model asset manifest/hash set, installation and synthesis on OPPO PGEM10. These remain NOT IMPLEMENTED / NOT TESTED.


## Superseded-generation cancellation verification — 2026-12-09

- JNI `nativeBeginRequest` now cancels the previous generation and advances the native TTS cancellation epoch before publishing the next generation token. This prevents a stale ODE run from continuing to consume CPU while the next request waits for the synthesis mutex.
- The updated code was verified on commit `8f0d5e9ae7ad9efb1d511d0649583a447d5dd44a`:
  - ARM64/API24 NDK compile/link + AAR hashes + ELF 16 KB LOAD alignment + five JNI exports: [48301380850 SUCCESS](https://github.com/sokfrut-tech/OGAM/actions/runs/48301380850).
  - Host cancellation/registry ASan+UBSan: [48301380930 SUCCESS](https://github.com/sokfrut-tech/OGAM/actions/runs/48301380930).
- The subsequent commits update README/audit/handoff only. Production app remains unchanged.
- Current next implementation slice: a separate research-only Android smoke application and Kotlin bridge. It must load only CPU LiteRT, accept model assets from app-private storage, expose explicit load/synthesize/cancel/unload, log duration/sample count/peak/RMS/memory, and avoid microphone, network, background services, and production `android/app/`.
- Device install and PGEM10 Russian corpus benchmark remain NOT TESTED.


## Latest continuation checkpoint — 2026-12-09 12:55 UTC

### OGAM research harness

- PR #2 remains OPEN / DRAFT / NOT MERGED. Production `android/app/` and main were not changed.
- Standalone research Android application now exists under `research/voice/supertonic-smoke/android-app/`.
- [Android smoke run 48303005047](https://github.com/sokfrut-tech/OGAM/actions/runs/48303005047) passed on head `7994add0f09eb5ccc7ae654369881a554350f1d8`: LiteRT 2.3.2 AAR/native hashes, C++ host test, NDK API24 arm64 JNI compile/link, ELF architecture/16 KB alignment/five JNI exports/no ORT or curl, Gradle debug APK build, native library packaging, and no INTERNET/RECORD_AUDIO permissions.
- Uploaded artifact ID `16284238446`, ZIP SHA-256 `b36f3e514b9afd5e97d12f13081e9333af6dfcf42b5a450710eaaf6b6a8fcd92`.
- The APK is CPU-only, offline, has a Russian test UI, copies user-selected extracted models to app-private storage, validates graph/tokenizer/voice-style filenames, loads, synthesizes and reports PCM metrics. It does not play audio and contains no model weights.
- A Kotlin Activity teardown/nativeCreate race was found and corrected on current head `177117f0477aef84e68285dc723417f36bfbba00`: native handle publication is posted to UI thread and the handle is destroyed if the Activity has already been torn down. Worker UI updates are guarded.
- Host ASan/UBSan tests passed on that Kotlin-fix head: [48303840574 SUCCESS](https://github.com/sokfrut-tech/OGAM/actions/runs/48303840574).
- Fresh Android build run [48303840354](https://github.com/sokfrut-tech/OGAM/actions/runs/48303840354) was IN_PROGRESS at this checkpoint; standard CI [48303840469](https://github.com/sokfrut-tech/OGAM/actions/runs/48303840469) was QUEUED. Refresh both before claiming current head fully green.

### Remaining OGAM gates
1. Add an exact model-asset SHA-256 manifest and validate every required graph, tokenizer and voice-style file before load.
2. Consider a separate audio playback/listening evaluation after the first PCM-only harness passes; current app does not play sound.
3. Install on physical OPPO PGEM10, load actual Supertonic-3 weights, run the Russian evaluation corpus, and measure load time, TTFA/RTF, PSS/RSS, CPU, temperature, battery and output quality.
4. No production integration until device evidence and explicit approval. Do not merge PR #2.

### Factory E0 / Scientific Center status

- Factory PR #42 remains OPEN / DRAFT / NOT MERGED; main is still `ac365f986b9cdae3f18bf32bc68a7d62d19801aa`.
- Added an independent synthetic event generator family `stratified_renewal_episode_clusters_v1`: 10 seeds × linked/negative-control = 20 runs, in addition to the parameter-held-out 80-run profile matrix.
- Retrieved actual workflow logs: independent family negative-control false discoveries 0; negative-control causal overclaims 0; linked-case mean TRAIN graph F1 1.0000; linked-case mean TEST Brier skill 0.7734; causal overclaims 0.
- The 80-run matrix exposes important weaknesses: latent common-cause dense cases average one false discovery/run; late regime-shift mean TRAIN graph F1 0.10 despite detection rate 1.0; missing/duplicate corruption creates 135.84 and 186.86 false alerts per 1,000 TEST events in the affected profiles. TRAIN graph F1 is not event-level TEST precision/recall/F1. All remain synthetic and share the same E0 evaluator.
- Fixed UPKB CHECKPOINT_INDEX: the E0 checkpoint record had incorrectly pointed to a Markdown narrative instead of a JSON checkpoint, causing UPKB validation and one Factory Core test to fail. Added schema-valid `UPKB/PROJECTS/UNIVERSAL_AI_FACTORY/E0_PARAMETER_HELDOUT_STRESS_CHECKPOINT_2026-12-09.json` and corrected the index.
- On PR head `4601472cb794426796596f6a18dd4aaa4441870f`, UPKB validation [48303754692], Factory Core & Scientific Center [48303754697], standard E0 benchmark [48303754868], and E0 stress/family holdout [48303754609] all passed.
- Then the JSON checkpoint and index were marked VERIFIED; fresh CI is running on the resulting head. Refresh latest PR #42 checks before claiming the newest head green.

### Next execution order
1. Refresh Factory PR #42 latest CI after checkpoint status update.
2. Refresh OGAM PR #2 Android NDK/Gradle and standard CI after Kotlin lifecycle fix.
3. Implement and test exact model asset SHA-256 manifest, pinned to a known model repository revision; do not accept filename-only validation as model provenance.
4. Keep event-level TEST precision/recall/F1 as future work requiring evaluator-only per-event labels and leakage audit.


## Model provenance and Kotlin lifecycle correction — 2026-12-09

- Identified candidate converted graph bundle: [Vocabook/Supertonic-3-LiteRT](https://huggingface.co/Vocabook/Supertonic-3-LiteRT), with four FP32 TFLite graphs, tokenizer/config and ten voice-style JSONs. Model card attributes conversion to PyTorch + `litert_torch.convert` from Supertone Supertonic-3 ONNX weights, base revision `3cadd1ee6394adea1bd021217a0e650ede09a323`, OpenRAIL-M license restrictions.
- Model card reports text-encoder parity max delta 0.11 (localized, mean ~0.00025); Russian audio evaluation is mandatory.
- New provenance audit: `research/voice/OGAM_SUPERTONIC_LITERT_MODEL_ASSET_PROVENANCE_2026-12-09.md`.
- Converted export repository revision and per-file SHA-256 values have NOT yet been independently captured. The app validates file names/structure only. Do not treat user-selected weights as authenticated.
- Further Kotlin review found a second edge case: if Activity teardown occurs after clearing `nativeHandle` but before the load worker starts, the previous handle could be leaked by an early worker return. The worker now destroys `previousHandle` before checking the teardown flag. This is on source head `86d8eb356f8247dc5bb7f0553606e2704d71f341`.
- Host and Android workflows were triggered for `86d8eb3`: Android ARM64/Gradle run [48304345233], ASan/UBSan host run [48304345244], standard CI [48304345271]. They were IN_PROGRESS/PENDING when this entry was written. Refresh before marking this Kotlin fix verified.
- A docs-only follow-up recorded model provenance in README and the audit. PR #2 remains Draft, no merge; production app untouched.


## Continuation checkpoint — 2026-12-09 20:17 UTC

### Repository / PR
- PR #2 remains OPEN / DRAFT / NOT MERGED; latest head before this handoff append: `7e47b3aa390715b7fea9f7cd6c11a1eedd8b474c`.
- Main remains `4095ecb39c8614f4cc8c3ab85b3f7733741e244d`; production `android/app/` unchanged.

### Verified research harness
- ARM64/API24 NDK + Gradle APK workflow [#48306663905](https://github.com/sokfrut-tech/OGAM/actions/runs/48306663905): SUCCESS on latest PR head.
- Host C++ cancellation/registry ASan+UBSan workflow [#48306663926](https://github.com/sokfrut-tech/OGAM/actions/runs/48306663926): SUCCESS on latest PR head.
- APK evidence artifact ID `16286436075`, digest `sha256:2dfcf71ff349da957ed46c7d7e4e86b6c3224b8ae5ee59562464065b3c0d2eb9`, expires 2026-12-23.
- Full monorepo CI [#48306663971](https://github.com/sokfrut-tech/OGAM/actions/runs/48306663971): FAILURE. This is a pre-existing base-branch problem: main's push CI [#45643808922](https://github.com/sokfrut-tech/OGAM/actions/runs/45643808922) failed on 2026-11-25 with the same missing `@offgrid/models` alias and unavailable `pro/ui/SyncScreen/ReceivingSection`. Latest PR run additionally fails broad TypeScript, dependency-cruiser, knip and coverage gates. Android tests job itself passed. Do not mark overall OGAM CI green.
- Native build/package/ELF and host concurrency checks are green. No physical device run or model load.

### Next safe work
1. Keep PR #2 Draft and production app untouched.
2. Implement a pinned immutable model-export revision and per-file SHA-256 manifest for the four LiteRT graphs, tokenizer/config and voice-style JSON assets. Do not rely on filename-only folder validation.
3. Add deterministic model asset manifest tests and reject missing, extra/changed files before native load.
4. Only then run physical PGEM10 installation/model load/Russian synthesis and record latency, PSS/RSS, CPU, temperature, battery and audio quality. These remain NOT TESTED.


## Model asset provenance follow-up — 2026-12-09 20:20 UTC

- Identified immutable historical LiteRT export snapshot: `Vocabook/Supertonic-3-LiteRT@e13f931596341c35afc6939d5d9a11ff6250b4db`.
- Its commit page lists the four FP32 TFLite graphs, tokenizer/config and ten voice-style JSON assets.
- Captured two exact Git LFS SHA-256 object IDs and sizes from the pinned commit metadata:
  - `vector_estimator.tflite`: 255,903,568 B, SHA-256 `0c5ac14eb5f701db1f59dced2370ed55aa529d0dc55d409b1c660d728ae3d1db`.
  - `vocoder.tflite`: 101,475,936 B, SHA-256 `a575208858a77a8ae25fa1a631b58e128df2549605b4ea3348f251efeda98959`.
- The current model repository main branch now displays a single `supertonic3 -litertlm.zip` asset rather than the earlier expanded 19-file tree. Do not mix the archive revision with the historical expanded revision.
- Still missing exact LFS hashes/sizes for duration predictor and text encoder, plus SHA-256 for config, tts.json, unicode_indexer.json and ten voice styles. The complete model bundle is therefore NOT authenticated and no app-side allowlist has been added.
- Updated provenance audit: `research/voice/OGAM_SUPERTONIC_LITERT_MODEL_ASSET_PROVENANCE_2026-12-09.md`.
- Do not fill missing digests from model-card sizes, guess hashes, or enable model load against a partial manifest. Next step is complete pointer metadata retrieval for the same immutable revision, then implement built-in full-manifest verification and tests.


## Continuation checkpoint — 2026-12-10 19:45 UTC

### PR and scope boundary
- PR #2 remains OPEN / DRAFT / NOT MERGED. Latest verified head: `a5004d2d593999282090a7fb2d36214cf1397b66`.
- Base `main` remains `4095ecb39c8614f4cc8c3ab85b3f7733741e244d`.
- PR #2 adds research/workflow files only; current PR files API reports 64 added files and no modified/deleted files. Production `android/app/` remains untouched.
- No physical OPPO PGEM10 device test has been performed.

### Fresh research-specific verification on exact PR head
- [ARM64/API24 NDK + Gradle APK smoke #48396705516](https://github.com/sokfrut-tech/OGAM/actions/runs/48396705516) — SUCCESS on exact head `a5004d2...`.
- [Host cancellation/registry ASan+UBSan #48396705451](https://github.com/sokfrut-tech/OGAM/actions/runs/48396705451) — SUCCESS on exact head.
- ARM64 workflow completed C++ cancellation tests, official Google Maven LiteRT 2.3.2 AAR hash checks, pinned dependency patch application, Android API24 `arm64-v8a` JNI cross-compile/link, ELF architecture/16-KB LOAD alignment/five JNI export/no ORT or curl checks, and Gradle debug APK build.
- APK evidence artifact ID `16332185881`, digest `sha256:c9d12143d8bf55c1fadef3522ed98fec91260e5d40ac707fb506e528574efb99`, size 6,620,187 bytes, expires 2026-12-23. [Workflow artifact page](https://github.com/sokfrut-tech/OGAM/actions/runs/48396705516).
- APK is an offline CPU-only research harness; it contains no model weights, requests no INTERNET/RECORD_AUDIO permission, and does not play audio.

### Full monorepo CI — failure classified against base
- [PR CI #48396705526](https://github.com/sokfrut-tech/OGAM/actions/runs/48396705526) — FAILURE; do not mark repository CI green.
- The same baseline failure class is present on base main: [main CI #45643808922](https://github.com/sokfrut-tech/OGAM/actions/runs/45643808922), dated 2026-11-25, failed Jest, type/architecture/knip and coverage gates.
- Exact Jest comparison: both main and PR report **88 failed, 15 passed, 103 total suites** and **187 failed, 159 passed, 346 total tests**. Both show unresolved `@offgrid/models` aliases across existing tests/modules.
- Type-check comparison shows the same missing workspace aliases in main and PR, including `@offgrid/models`, `@offgrid/sync`, `@offgrid/speech`, `@offgrid/ui` and `@offgrid/rag/documents`. This is not introduced by the isolated research-only PR.
- The PR Android test job fails during Gradle dependency resolution because Maven Central returned HTTP 429 for Gson 2.9.1. The earlier main CI Android test job passed. Treat this PR Android failure as a transient external rate-limit observation, not as evidence of a source compile regression.
- The PR's research-specific NDK/APK and host tests are green independently of the broader monorepo gates.

### Remaining gates
1. Pin a complete immutable model export revision and exact SHA-256 manifest for all four graphs, tokenizer/config and ten voice-style assets; enforce the manifest in the smoke app before native load. Current app checks structure/filenames, not cryptographic model identity.
2. Install APK and load real model weights on physical OPPO PGEM10.
3. Run Russian corpus and measure synthesis success/audio quality, load time, TTFA/RTF, PSS/RSS, CPU, temperature and battery.
4. Only after device evidence consider audio playback and production integration. Keep PR #2 Draft; no production app changes or merge without explicit user approval.


## Continuation checkpoint — 2026-12-11 05:23 UTC

### Repository / scope
- PR #2 remains OPEN / DRAFT / NOT MERGED.
- Latest PR head: `761f8b4c9b62fb1a2ad7a65fc029a5f50e9dc5a6`.
- Main remains `4095ecb39c8614f4cc8c3ab85b3f7733741e244d`.
- PR file list confirms no production `android/app/` changes; all current work remains under `research/voice/supertonic-smoke/` and research documentation.
- No physical OPPO PGEM10 installation or model execution has been performed.

### New structural model-bundle validation
- Added `ModelAssetLayout.kt`: requires exactly one each of four base TFLite graphs and `config.json`; one tokenizer directory with `tts.json` + `unicode_indexer.json`; and exactly one of each ten voice style JSONs F1–F5 / M1–M5.
- Added four JVM unit tests: valid complete bundle, missing voice style rejection, duplicate required graph rejection, and missing config rejection.
- The ARM64 build workflow now runs `:app:testDebugUnitTest` before `:app:assembleDebug`.
- Model folder replacement now stages and validates the incoming tree first, preserves the existing model folder as a rollback backup, then promotes the staged folder. If promotion fails, it attempts to restore the previous folder.
- This is **structural validation only**, not cryptographic model authentication. The complete pinned-export SHA-256 manifest is still missing; no trust/authenticity claim is made.

### Fresh exact-head verification
- [ARM64/API24 NDK + ELF + Gradle APK + JVM tests #48719901879](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901879) — SUCCESS on exact head `761f8b4...`.
  - Native AArch64/API24 compile/link passed.
  - ELF has three `PT_LOAD` segments aligned to `0x4000` (16 KB); exactly five JNI exports; no ONNX Runtime or libcurl dependency.
  - `:app:testDebugUnitTest` and `:app:assembleDebug` both completed; APK includes `libLiteRt.so` and `libjarvis_supertonic_smoke.so`; INTERNET and RECORD_AUDIO permissions remain absent.
  - Evidence artifact ID `16488908141`, size 6,623,258 bytes, ZIP digest `sha256:074b5e9fb38396e3109b02c173cb80859fffa1d2b6c98d1147d8d878679040b7`, expires 2026-12-25.
- [Host cancellation/registry ASan+UBSan #48719901991](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901991) — SUCCESS on the same head.
- [Full OGAM monorepo CI #48719901904](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901904) — still IN PROGRESS at checkpoint time; Jest, type/architecture/knip and coverage jobs have already failed. The known failure class matches the existing main-branch baseline; do not mark overall monorepo CI green. Refresh final run status before reporting.

### Remaining gates
1. Retrieve complete LFS pointer metadata and byte-level hashes for all required model assets from immutable export revision `e13f931596341c35afc6939d5d9a11ff6250b4db`; the two already captured graph hashes are insufficient.
2. Embed a built-in trusted manifest and verify every file's path, size and SHA-256 before native load. Reject partial manifests.
3. Install on physical OPPO PGEM10, load the pinned model bundle, run Russian synthesis and record latency, PSS/RSS, CPU, temperature, battery and audio quality.
4. Keep PR #2 Draft; no merge or production integration without explicit user approval.


## Readback after documentation follow-up — 2026-12-11 05:24 UTC

- PR #2 current head at this readback: `43649b1cf14c7cf45291e9a90da6a32782a6dedd`; it is still OPEN / DRAFT / NOT MERGED.
- Latest source/tested head: `761f8b4c9b62fb1a2ad7a65fc029a5f50e9dc5a6`. Commits after that are documentation-only (`5438eedd...` handoff and `43649b1...` README); no app/native/test source changed.
- Exact source-head Android verification: [#48719901879 SUCCESS](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901879), including four JVM layout tests, Gradle debug APK, ARM64/API24 JNI build and ELF checks.
- Exact source-head host verification: [#48719901991 SUCCESS](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901991).
- Documentation-only follow-up rerun [#48720235909](https://github.com/sokfrut-tech/OGAM/actions/runs/48720235909) was still building the APK at this readback; host rerun [#48720235839](https://github.com/sokfrut-tech/OGAM/actions/runs/48720235839) passed. Refresh #48720235909 before asserting the documentation-only head has a new green ARM64 run.
- Broad monorepo CI [#48719901904](https://github.com/sokfrut-tech/OGAM/actions/runs/48719901904) was CANCELLED after Jest/type/architecture/knip/coverage jobs had already failed. The known failures match the base-branch CI baseline; the research-specific host and ARM64 workflows are separate and green on the tested source head.
- Main remains `4095ecb39c8614f4cc8c3ab85b3f7733741e244d`; no production `android/app/` changes.
