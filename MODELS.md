# Models

The recogniser uses the **v5 colour** handwritten-maths model from `github.com/windwerfer/handwritten-math-latex` (training and export live there and in `/workspace/handwriter`). Exported to ONNX fp16 (encoder + decoder) by `scripts/export_onnx.py`; parity: fp16 gives identical output to PyTorch on 200 test samples.

## Licence
- Weights: **CC BY-NC-SA** (MathWriting-derived). Architecture/vocabulary: **AGPL** (Texo).
- Therefore: nothing model-related is in git or in the APK. The app ships only code (MIT) and downloads/reads the model at runtime when the user installs it. See `docs/agents/decisions.md` D4.

## Distribution bundle
Stored (uncompressed) zip `handwriter-v5-colour-onnx.zip` with `encoder_fp16.onnx`, `decoder_fp16.onnx`, `tokenizer.json`. Local copy: `/workspace/xnotes-model/bundle/`. Unpacked dev copy: `/workspace/xnotes-model/v5-colour/`.

| File | SHA-256 |
|---|---|
| `handwriter-v5-colour-onnx.zip` (40168555 bytes) | `9bd32d0a8d148bd896220753421a40d6c025154fc55f0babe87856d62bc73748` |
| `encoder_fp16.onnx` | `edc5925128c631c93c92d76068c4b4f361c52cf4c14b42e5fc2279204a72a456` |
| `decoder_fp16.onnx` | `c37ce4ed9d72fa0e61b11793def83dd6379f30883acbc8114ecba3a75378d90c` |
| `tokenizer.json` | `1240f9d178e1ad2a0076fe95ba62e332871c702accdd5ce3ae3ef33ffd6c3a1e` |

The same values are in code in one place: `ailasso/core/.../ModelBundle.kt` (checked against the local bundle by `ModelBundleTest`).

Download URL (placeholder, **no release exists yet**): `https://github.com/windwerfer/handwritten-math-latex/releases/download/v5-onnx/handwriter-v5-colour-onnx.zip` (`ModelBundle.DOWNLOAD_URL`, the only place it is written in code).

## I/O contract
Encoder `pixel_values f32[1,3,384,384]` to `f32[1,144,384]`; decoder `input_ids i64[1,T]`, `encoder_hidden_states` to `logits f32[1,T,687]`; no KV cache; greedy from `<s>`=0 until `</s>`=2 (max 255 steps).
