# Supertonic-3 quantized candidates for PGEM10 — research checkpoint

Date: 2026-12-09  
Scope: research-only comparison; no production app changes.

## Current verified baseline

The isolated smoke harness currently builds the FP32 LiteRT graph bundle with LiteRT 2.3.2 and CPU execution. The APK contains the native libraries but no model weights. The app expects the user to select an extracted folder containing the four graphs, tokenizer/config and voice styles. It does not authenticate a model bundle yet and has not been run on the physical PGEM10.

## Candidate A — LiteRT WI8 / AFP32, CPU path

Repository: https://huggingface.co/q3146dq4/Supertonic-3-LiteRT-WI8-AFP32

The repository tree reports approximately 139 MB and four LiteRT/TFLite graphs. Its model card describes:
- duration predictor: Dynamic WI8 / AFP32;
- text encoder: FP32;
- vector estimator: Dynamic WI8 / AFP32;
- vocoder: selective WI8 / AFP32, retaining sensitive operations in FP32.
- Snapdragon 690 Android / LiteRT XNNPACK CPU measurements: RTF 0.305 at 4 steps and 0.513 at 8 steps, compared with 0.667 / 1.205 for the cited original FP32 LiteRT model (2.19× / 2.35× faster, respectively).

These are third-party model-card measurements on Snapdragon 690, not PGEM10 measurements. The WI8 repository describes itself as inference-model files only and its visible tree does not show the tokenizer/config or voice-style assets. Those supporting assets would need to be sourced from a pinned, compatible Supertonic-3 base revision and verified independently. The model card identifies the base as Supertonic-3 and the export as based on the Soniqo LiteRT graphs.

Immutable references surfaced during the audit:
- WI8 duration predictor update commit: `c4b6cddb75f8c16bcfdc08ad16b6260a40467a80`.
- Its updated duration predictor LFS SHA-256: `9ef32ccf610b70096feefb7ac968033e2c3ab661eb3016c77b14098b502bf40b`, size 1,178,224 bytes.
- Earlier selective-PTQ graph upload commit: `ae1d8bdb9e69d4b5f15f7d3b2a1622bc0caa24fd`.
- Earlier LFS hashes from that upload: text encoder `0ad85abb7145091a46beee886c9692050a894352b65e673b4e8c46c954274fd0` (35,767,224 B); vector estimator `d622092606b6cb21ddb3cd6d448e2b998f54df721236e3620bba681cb0457f0b` (66,425,824 B); vocoder `5041a263770b0b14088d6caf01c737beede83cab97ed9b0fa18bd8f9a70920e2` (35,432,880 B). These hashes are recorded as file-level evidence from the cited upload commit, not yet as a complete verified bundle manifest for the current model head.

**Assessment:** promising first alternative for the existing LiteRT CPU harness because the runtime and graph format remain LiteRT. Before testing, pin one immutable repository revision, retrieve all graph files and compatible base assets, verify all SHA-256 values, inspect signatures/shapes/operator compatibility with LiteRT 2.3.2, and run parity/listening checks. Do not treat Snapdragon 690 figures as a prediction of Snapdragon 8 Gen 2 performance.

## Candidate B — strict W8A16 QNN QDQ, Qualcomm HTP path

Repository: https://huggingface.co/q3146dq4/supertonic-3-w8a16-qnn-qdq

The model card describes an unofficial strict W8A16 ONNX/QDQ derivative for Qualcomm QNN/HTP. The visible repository tree reports approximately 110 MB and includes ONNX assets, voice styles, a license and quantization manifests. The model card explicitly recommends disabling CPU Execution Provider fallback when checking full HTP offload; otherwise CPU partitions can silently execute and create a false NPU-success claim.

The model-card validation reports CPU full-chain quality metrics for multiple inference-step counts, but the inspected material does not establish a PGEM10/SM8550 HTP runtime result. This is not a drop-in replacement for the current LiteRT 2.3.2 JNI adapter: it requires an ONNX/QNN runtime path, compatible Qualcomm QNN libraries/delegate, Android packaging and a strict no-fallback device test.

**Assessment:** potentially the more relevant hardware-acceleration research path for Snapdragon 8 Gen 2, but materially higher integration and verification cost. Keep it separate from the LiteRT smoke harness until QNN runtime availability, binary compatibility, licensing, model manifests and device test plan are established.

## Decision and next experiments

1. Keep the current verified FP32 LiteRT build as the reference baseline; do not change production code.
2. First test Candidate A in a separate research model bundle: verify exact four-graph LFS blobs, base tokenizer/config/voice-style revision, SHA-256 manifest, input/output signatures and LiteRT 2.3.2 loading.
3. Run identical Russian short/medium/long prompts at 4 and 8 flow steps against FP32 and WI8 on the same Android device, with warm-up and repeated measurements. Record model load time, first PCM latency, RTF, peak/PSS, output sample count, cancellation latency and thermal state.
4. Only after Candidate A has repeatable PGEM10 results, decide whether to test Candidate B with Qualcomm QNN. QNN success must prove HTP execution with CPU fallback disabled.
5. Keep all candidates, benchmark reports and APKs research-only until Russian listening tests, resource/thermal measurements and crash/cancellation tests pass on the physical device.

## Evidence boundary

No quantized candidate has been loaded or synthesized on the user's OPPO Find X6 Pro PGEM10. The values above are repository metadata and model-card claims, not independently reproduced results. No model is selected as the winner.
