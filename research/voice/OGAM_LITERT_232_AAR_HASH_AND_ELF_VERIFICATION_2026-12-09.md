# LiteRT 2.3.2 AAR Independent Verification Addendum (2026-12-09)

- **Date:** 2026-12-09
- **Repository / Branch:** `sokfrut-tech/OGAM` / `docs/research-breeno-coloros-2026-11-22` (PR `#2`, Draft)
- **Prior Baseline Already Present on Branch:** `adef1c846` (`OGAM_LITERT_232_BINARY_PROVENANCE_AND_ABI_AUDIT_2026-11-23.md`), `4449f9daa`, and `85a9326f4` (`supertonic-smoke/README.md`) already resolved the earlier ChatGPT DNS block (`3607a7e68`), verified `2.3.2` AAR/ELF hashes, and passed isolated Android NDK r27d API-24 `arm64-v8a` smoke cross-compilation + C++ TSan/ASan cancellation stress tests.
- **Purpose of This Pass:** Independent re-verification on `2026-12-09` directly against Google Maven (`maven-metadata.xml`, `.aar`, `.aar.sha256` sidecar, `.pom`), plus explicit `PT_LOAD` 16 KB page-alignment check and `.dynsym` defined-symbol count on `jni/arm64-v8a/libLiteRt.so`. **No binaries (`.aar`/`.so`) were committed to git; production app files were untouched.**

---

## 1. Google Maven Provenance & Metadata (`2026-12-09`)

- **`maven-metadata.xml`** (`https://dl.google.com/dl/android/maven2/com/google/ai/edge/litert/litert/maven-metadata.xml`):
  - `<latest>2.4.1</latest>`, `<release>2.4.1</release>`, `<lastUpdated>20261126074605</lastUpdated>`.
  - Target pinned version `2.3.2` remains published and serves `HTTP 200`.
- **`.aar` vs `.aar.sha256` sidecar match:**
  - `litert-2.3.2.aar`: `7,640,090` bytes, computed SHA-256 `4d1f26b47f89e501940cbfb6e165faf3e600a7213af02e9816d39a49614bf702`.
  - Official Google Maven `litert-2.3.2.aar.sha256`: `4d1f26b47f89e501940cbfb6e165faf3e600a7213af02e9816d39a49614bf702` (**exact match**).
- **`litert-2.3.2.pom`:**
  - `1,167` bytes, SHA-256 `54cfcbd53e2237cf962cdf0c630d844d9a5f08f2f273af5f58db74aad2e958cc`.
  - License: `The Apache Software License, Version 2.0`.
  - Single compile dependency: `com.google.ai.edge.litert:litert-api:2.3.2`.

---

## 2. Verified ZIP Contents of `litert-2.3.2.aar` (10 Entries)

| ZIP Member | Uncompressed Size (bytes) | Compressed Size (bytes) | SHA-256 |
|---|---:|---:|---|
| `AndroidManifest.xml` | `823` | `499` | `192aa9eabe8d96c9924d1f6784f32ccd9a0674a4888704fa7fb066854926b075` |
| `classes.jar` | `25,390` | `23,542` | `0c95900ba8e9c853987b39b10b56d8d232ffbb4a965693e827011f575df8e4d9` |
| `res/` | `0` | `2` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `R.txt` | `15,419` | `2,598` | `a0a3ad39248f00a536b335d366836cb40942dff9c1e981b48046f49d6f25d090` |
| `proguard.txt` | `214` | `98` | `ddbff224caf6235e27c36c9486058f8adad3bb23451d0ccd4086a29fdce2aa68` |
| `jni/arm64-v8a/libLiteRt.so` | `5,629,696` | `2,337,938` | `6acacb3cb6b96b5a4f23b45d7bb8df2b305458ec894d62f646224b73d180dbd5` |
| `jni/armeabi-v7a/libLiteRt.so` | `3,653,808` | `1,919,702` | `e16cc9d21b3cff9dc614b12e040d5984ea35afb634940dbbe9baf6b6db432c93` |
| `jni/x86_64/libLiteRt.so` | `7,784,496` | `3,129,947` | `0167cf5f2b61e0e866e9a27ab794bea161652f129bdd51dad3a7cae8173dd540` |
| `LICENSE` | `13,575` | `4,855` | `71c6915d04265772a0339bed47276942c678b45cc01534210ebe6984fd1aec65` |
| `THIRD_PARTY_NOTICE.txt` | `1,960,672` | `219,553` | `db6e1ff4b16c11eb01c45f135928527a50a05282739054686793ec70f442f119` |

---

## 3. ELF64 Analysis of `jni/arm64-v8a/libLiteRt.so`

- **Header:** `ELF64`, little-endian (`LSB`), `ET_DYN`, `EM_AARCH64` (`183`).
- **`PT_LOAD` Alignment:** `[16384, 16384, 16384]` — all 3 load segments are **16 KB page-aligned** (Android 15/16 `PGEM10` compliant).
- **`DT_SONAME`:** `libLiteRt.so`
- **`DT_RPATH` / `DT_RUNPATH`:** empty (`[]`)
- **`DT_NEEDED`:** `libdl.so`, `libGLESv3.so`, `libEGL.so`, `libm.so`, `liblog.so`, `libc.so`
  - Contains `onnx` / `onnxruntime`: **No (`false`)**
  - Contains `curl` / `libcurl`: **No (`false`)**
- **Exported defined `.dynsym` symbols (`st_shndx != 0`, `GLOBAL`/`WEAK`):**
  - Total defined exported symbols: `702`
  - `LiteRt*` C API exports: `435` (including `LiteRtCreateEnvironment`, `LiteRtCreateModelFromFile`, `LiteRtCreateCompiledModel`, `LiteRtRunCompiledModel`, `LiteRtCreateTensorBufferFromHostMemory`, `LiteRtLockTensorBuffer`, `LiteRtUnlockTensorBuffer`, `LiteRtDestroyCompiledModel`, `LiteRtDestroyModel`, `LiteRtDestroyEnvironment`)

---

## 4. Remaining Open Gates (Unchanged Status)

- Isolated smoke compile against `soniqo/speech-core@59b9d790` + NDK r27d (`libjarvis_supertonic_smoke.so`) and host TSan/ASan stress tests were already recorded on `2026-11-23` at `85a9326f4`.
- **Still `OPEN / NOT TESTED`:**
  - Production `android/app/` integration (intentionally gated until device benchmark).
  - Physical `OPPO Find X6 Pro (PGEM10)` runtime synthesis, latency (`TTFA`/`RTF`), thermal/memory behavior, and Russian corpus quality comparison.
  - Note: PR `#2` stays `OPEN` and `Draft`.
