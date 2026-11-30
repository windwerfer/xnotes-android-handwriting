# Models

The recogniser uses the **v5 colour** handwritten-maths model from `github.com/windwerfer/handwritten-math-latex` (training and export live there and in `/workspace/handwriter`). Exported to ONNX fp16 (encoder + decoder) by `scripts/export_onnx.py`; parity: fp16 gives identical output to PyTorch on 200 test samples.

## Licence
- Weights: **CC BY-NC-SA** (MathWriting-derived; the model was trained on MathWriting, CC BY-NC-SA 4.0). Architecture/vocabulary: **AGPL** (Texo).
- Therefore: nothing model-related is in git or in the APK. The app ships only code (MIT) and the user installs the model at runtime (import a file, or the debug-only direct download). See `docs/agents/decisions.md` D4.

## Release
- Release page (shown in the app's model-missing dialog): https://github.com/windwerfer/handwritten-math-latex/releases/tag/model-v5
- Asset: https://github.com/windwerfer/handwritten-math-latex/releases/download/model-v5/handwriter-v5-fp16.zip
- Local copy: `/workspace/release_v5/handwriter-v5-fp16.zip` (unpacked beside it). The ONNX/tokenizer files are byte-identical to the dev copy `/workspace/xnotes-model/v5-colour/`.

| Item | SHA-256 |
|---|---|
| `handwriter-v5-fp16.zip` (37162350 bytes) | `fa5110bf6a0218c6102465caf86c426e89f147cc081750b52c23ea2a6f7013ba` |
| `encoder_fp16.onnx` | `edc5925128c631c93c92d76068c4b4f361c52cf4c14b42e5fc2279204a72a456` |
| `decoder_fp16.onnx` | `c37ce4ed9d72fa0e61b11793def83dd6379f30883acbc8114ecba3a75378d90c` |
| `tokenizer.json` | `1240f9d178e1ad2a0076fe95ba62e332871c702accdd5ce3ae3ef33ffd6c3a1e` |

Zip layout: one folder `handwriter-v5-fp16/` holding `encoder_fp16.onnx`, `decoder_fp16.onnx`, `tokenizer.json`, `tokenizer_config.json`, `special_tokens_map.json`, `parity.json`, `MODEL_LICENSE.txt` and `SHA256SUMS` (`sha256sum` format, covers the other seven). Only these names are unpacked; any other entry makes the install fail.

All values live in code in one place: `ailasso/core/.../ModelBundle.kt` (checked against the local zip by `ModelBundleTest`).

## Install flow (`ModelInstaller`, `ModelStore`, pure JVM in core)
1. Zip SHA-256 must equal the pinned constant (fails fast on a wrong file).
2. Unpack into `filesDir/ailasso/model-v5.tmp/` (zip-slip safe: canonical path must be directly inside the temp dir; only the eight expected names; no duplicates; all must be present).
3. Verify every file against `SHA256SUMS`, and encoder/decoder/tokenizer also against the pinned hashes above.
4. Atomic rename to `filesDir/ailasso/model-v5/`; the temp dir is always removed.
5. "Installed" on a tap = all files present and a verification cached by (size, mtime) of each file in `filesDir/ailasso/model-v5.verified`; a changed file triggers a full re-hash.

Sources of the zip: SAF import (any stream is copied to `cacheDir/ailasso/`, then installed, then deleted) or the debug-only direct download of the asset URL.

## I/O contract
Encoder `pixel_values f32[1,3,384,384]` to `f32[1,144,384]`; decoder `input_ids i64[1,T]`, `encoder_hidden_states` to `logits f32[1,T,687]`; no KV cache; greedy from `<s>`=0 until `</s>`=2 (max 255 steps).
