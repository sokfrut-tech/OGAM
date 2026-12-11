# Supertonic-3 LiteRT model asset provenance — 2026-12-09

## Purpose

Record the current model-bundle candidate for the isolated Supertonic smoke APK. This is a provenance and compatibility checkpoint, not a verified asset manifest. No model weights are embedded in the APK or committed to OGAM.

## Candidate bundle

- Repository: [Vocabook/Supertonic-3-LiteRT](https://huggingface.co/Vocabook/Supertonic-3-LiteRT)
- Format: four FP32 LiteRT/TFLite graphs plus tokenizer/config and voice-style JSON.
- Expected graph filenames:
  - `duration_predictor.tflite`
  - `text_encoder.tflite`
  - `vector_estimator.tflite`
  - `vocoder.tflite`
- Companion files: `tts.json`, `unicode_indexer.json`, and `voice_styles/F1.json` through `voice_styles/F5.json`, `voice_styles/M1.json` through `voice_styles/M5.json`.
- Model card describes fixed input shapes T=128 and L=64 in the referenced revision; text must be chunked/padded within those limits.
- Export lineage in the model card: original Supertone Supertonic-3 ONNX weights -> PyTorch modules -> `litert_torch.convert` (torch.export -> StableHLO -> TFLite).
- Base model revision cited by the model card: `Supertone/supertonic-3@3cadd1ee6394adea1bd021217a0e650ede09a323`.
- License: OpenRAIL-M / OpenRAIL with use-based restrictions inherited from the source model. Review the full license and attribution obligations before redistribution.

## Numerical parity warning

The model card reports graph parity against ONNX Runtime:
- duration predictor maximum absolute delta: 4.1e-05.
- vector estimator maximum absolute delta: 5.6e-03.
- vocoder maximum absolute delta: 2.6e-04.
- text encoder maximum absolute delta: 1.1e-01 (localized; mean approximately 2.5e-04), explicitly marked as a warning.

This is not proof of Russian speech quality. The text encoder discrepancy must be covered by an actual Russian corpus, waveform comparison and listening evaluation before selecting this bundle for production.

## Revision and hash status

**NOT VERIFIED / NOT PINNED YET.**

- The Hugging Face model page was inspected, but the complete current repository tree at an immutable export-repository revision was not independently retrieved.
- No SHA-256 values for the four TFLite graphs, tokenizer/config files or ten voice styles have been captured directly.
- The smoke APK currently checks expected filenames and directory structure only; it does not authenticate or verify model-file hashes.
- The source model base revision is recorded above, but this is not the same as an immutable revision of the converted LiteRT export repository.
- Do not claim that a user-selected model directory is authentic or byte-identical merely because its filenames pass validation.

## Required next step

1. Resolve and pin an immutable revision of the LiteRT export repository (not just the upstream ONNX base model).
2. Retrieve its full tree and file sizes; capture SHA-256 for every required graph, tokenizer/config and voice-style JSON directly from the pinned bytes.
3. Record the exact export commit, base-model commit, model license and any conversion changes.
4. Add a built-in allowlisted manifest to the research app and verify path, size and SHA-256 before model load. Reject missing, duplicate, unexpected or mismatched files; avoid accepting a manifest that is merely supplied alongside untrusted files without an independently pinned expected digest.
5. Keep the CPU-only device run separate from Qualcomm HTP/NPU work. No NPU claim follows from using LiteRT alone.

## Sources

- [Vocabook/Supertonic-3-LiteRT model card](https://huggingface.co/Vocabook/Supertonic-3-LiteRT)
- [Supertone/supertonic-3 source model](https://huggingface.co/Supertone/supertonic-3)
- [Supertonic-3 paper](https://arxiv.org/abs/2503.23108)

## Status

- Research candidate identified: YES.
- Conversion lineage and model-card parity claims reviewed: YES.
- Immutable export revision independently pinned: NO.
- Model asset SHA-256 manifest captured: NO.
- App-side hash verification implemented: NO.
- Physical OPPO PGEM10 model load/synthesis: NOT TESTED.


## Immutable export-revision discovery — 2026-12-09

A historical immutable export snapshot has now been identified from the Hugging Face commit page:

- Export repository: `Vocabook/Supertonic-3-LiteRT`
- Candidate immutable commit: `e13f931596341c35afc6939d5d9a11ff6250b4db`
- The commit page lists 19 files: four LiteRT graphs, `tts.json`, `unicode_indexer.json`, `config.json`, and ten voice-style JSON files, plus README and Git LFS attributes.
- Source model remains `Supertone/supertonic-3@3cadd1ee6394adea1bd021217a0e650ede09a323`.
- Verified directly from the commit page's Git LFS pointer metadata:
  - `vector_estimator.tflite`: 255,903,568 bytes; SHA-256/LFS OID `0c5ac14eb5f701db1f59dced2370ed55aa529d0dc55d409b1c660d728ae3d1db`.
  - `vocoder.tflite`: 101,475,936 bytes; SHA-256/LFS OID `a575208858a77a8ae25fa1a631b58e128df2549605b4ea3348f251efeda98959`.
- The current repository `main` tree has since changed to a single `supertonic3 -litertlm.zip` asset (commit short ID `4d2b6c7`); this is not the same directory layout as the earlier 19-file snapshot.

### Still missing before pinning an app allowlist

- Exact LFS SHA-256 and sizes for `duration_predictor.tflite` and `text_encoder.tflite`.
- Exact SHA-256 and sizes for `config.json`, `tts.json`, `unicode_indexer.json`, and all ten voice-style files.
- Byte-level retrieval/verification of the full asset set from the immutable commit.

The two captured graph hashes are useful evidence but **not a complete manifest**. Do not enable model loading against this partial allowlist, do not infer missing hashes from model-card sizes, and do not claim the model bundle is authenticated. The next step is to retrieve the exact LFS pointer metadata for every required asset from the pinned commit, then add a built-in complete manifest and app-side size+SHA-256 checks.
