# Testing

## Layers
1. **Unit, pure JVM** (`:ailasso:core:test`): renderer vs golden PNGs (byte-identical), preprocessing vs golden tensors (0 differing floats), tokenizer/normaliser vs Python cases, decoder loop with scripted decoders, `MiniJson`, `PipelineRecognizer`/`FakeRecognizer`.
2. **Fixture integrity**: `GoldenManifestTest` checks the SHA-256 of every expected PNG against `golden/png.sha256` (in addition to the pixel comparison); `ModelBundleTest` checks `ModelBundle` hashes against the local bundle.
3. **End-to-end with the real model** (`EndToEndTest`, desktop ORT): all fixtures give the Python token ids and LaTeX. Skipped (JUnit `Assume`) without the model dir: `/workspace/xnotes-model/v5-colour`, override with `-Pailasso.model.dir=...` or env `AILASSO_MODEL_DIR`. `ModelBundleTest` is skipped without the zip (`AILASSO_BUNDLE` overrides the path).
4. **Android module** (`:ailasso:android:testDebugUnitTest`, part of `testDebugUnitTest`, plain JVM, no Robolectric): `AiLassoSettingsTest` (mode persistence/fallbacks), `PauseDetectorTest` (continuous-mode debounce, fake clock), `ResultPresenterTest` (result states with `FakeRecognizer`), `ModelSetupTest` (import/download flow with synthetic zips and streams).
5. **Installer** (`ModelInstallerTest` in core): synthetic zips: good, bad zip hash, not a zip, bad file hash, zip-slip, unexpected entry/folder, missing file, pinned-hash mismatch; with the real zip present, a full install + cache check.
6. **Stroke adapter** (`XnotesInkTest` in `:app`): plain JVM; xnotes `Stroke`/`Page` are pure Kotlin.
7. **Formula object (Replace / Restore, S7)**, plain JVM: core `FormulaReplacementTest`, `FormulaPlacementTest`, `ExchangeTest`; `:app` `FormulaReplacerTest`, `FormulaCommandsTest` (real `History` + `Page` / `InfiniteDocument`), `FormulaCodecTest` (both codecs, old reader simulated by renamed keys). A fake `FormulaRenderer` writes a stub PNG, so no Bitmap is needed.
8. **Device** (not automatable here), everything below is unverified until run on a phone:
   - the SAF file picker and the import of a real 37 MB zip from storage;
   - the debug direct download (network, GitHub redirect);
   - real ORT on Android: load time, memory, recognition speed, `min(4, cores)` threads;
   - the toolbar button, badge, glide circle, mode menu, lasso gesture with the pen, the two dialogs (layout, keyboard, rotation);
   - the LaTeX preview rendering of real model output (`com.hrm.latex` composable);
   - the release (R8) build behaviour with no ORT.
   - **Replace / Restore (S7):** the formula picture really drawn by `MathRendering` (sharpness, colour = ink colour, also on a dark theme), its size/position against the handwriting in both modes, move/resize/copy/delete of the picture, Restore ink from the selection bar (placement of the ink after moving or scaling the formula), undo/redo of Replace and Restore with the real undo buttons (paged repaint of the touched regions, canvas GPU update), save and reopen (formula still there, Restore still works), PDF export / thumbnail show only the formula while ink is hidden, a lasso over a picture plus ink, behaviour with the engine still loading (Replace says it could not draw).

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
