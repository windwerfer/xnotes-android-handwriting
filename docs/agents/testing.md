# Testing

## Layers
1. **Unit, pure JVM** (`:ailasso:core:test`): renderer vs golden PNGs (byte-identical), preprocessing vs golden tensors (0 differing floats), tokenizer/normaliser vs Python cases, decoder loop with scripted decoders, `MiniJson`, `PipelineRecognizer`/`FakeRecognizer`.
2. **Fixture integrity**: `GoldenManifestTest` checks the SHA-256 of every expected PNG against `golden/png.sha256` (in addition to the pixel comparison); `ModelBundleTest` checks `ModelBundle` hashes against the local bundle.
3. **End-to-end with the real model** (`EndToEndTest`, desktop ORT): all fixtures give the Python token ids and LaTeX. Skipped (JUnit `Assume`) without the model dir: `/workspace/xnotes-model/v5-colour`, override with `-Pailasso.model.dir=...` or env `AILASSO_MODEL_DIR`. `ModelBundleTest` is skipped without the zip (`AILASSO_BUNDLE` overrides the path).
4. **Android module** (`:ailasso:android:testDebugUnitTest`, part of `testDebugUnitTest`): wiring only for now; uses `FakeRecognizer` from core.
5. **Device** (not automatable here): see AGENTS.md.

CLI for manual checks: `./gradlew :ailasso:core:recognize --args="strokes.json out.png [modelDir]"` (paths relative to the repo root; strokes are `[[[x,y],...],...]`). The PNG is pixel-identical to the golden render but not byte-identical (different PNG encoder).

## Fixtures
`ailasso/core/src/test/resources/golden/`: 10 synthetic inks (CC0) with `.ink.json`, `.png`, `.tensor.f32.gz`, `.json`, plus `tokenizer_cases.json` and `png.sha256`. Synthetic on purpose: no real person's handwriting is committed, and parity only needs deterministic input (D3).

Regenerate (needs the sibling `handwriter` repo with cv2 5.1.0 + Pillow; do not edit by hand), then refresh the manifest:
```
/workspace/handwriter/.venv/bin/python /workspace/handwriter/tools/golden_for_android.py --out /workspace/xnotes-android-handwriting/ailasso/core/src/test/resources/golden
cd ailasso/core/src/test/resources/golden && sha256sum *.png > png.sha256
```

## Fakes and clocks
- `FakeRecognizer` (core main): scripted result, records inputs, `failure` to simulate errors. Use it for UI and integration tests; never load ORT in them.
- Continuous mode (later) must take an injectable clock/scheduler (a `TimeSource`-style parameter, no `System.currentTimeMillis()`/`delay` hard-wired), so debounce tests advance a fake clock instead of sleeping.
