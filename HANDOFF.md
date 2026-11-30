# Handwritten-math → LaTeX test feature: handoff

Branch `handwriting-latex-test`. Companion project (read-only reference): `/workspace/handwriter` (Python training + export).
Model files (NOT in repo, NOT bundled): `/workspace/xnotes-model/v5-colour/` (`encoder_fp16.onnx`, `decoder_fp16.onnx`, `decoder_int8.onnx`, `tokenizer.json`).

## 0. Status
- **Done (session 2): the pure-JVM core and its tests, no UI.** Renderer, preprocessing, tokenizer/LaTeX normaliser and decode loop are in `com.xnotes.mathrec`. Parity with Python is **bit-exact** (§6).
- **Next: UI + ORT on Android** (§9).

## 1. Goal and UX spec (user)
A single new toolbar tool: a **lasso icon with "AI" inside**. Long-press opens the mode menu the same way other xnotes tools do (`ui/ToolMenu.kt` / `ToolPopupHost`); the current mode shows as a **small badge** on the button. Output is always LaTeX/text as a suggestion or result; **ink is never replaced automatically**.

| Mode | Behaviour |
|---|---|
| 1 **Continuous** | Watches writing. After a short pause (e.g. 800 ms with no pen-down) it recognises the recent strokes and, **if confidence ≥ threshold**, shows the LaTeX/text as a tap-to-accept suggestion chip. |
| 2 **Lasso + background** | Lassoed ink → LaTeX, with an **"include background" toggle** that adds the PDF text layer under the lasso area. The model reads only handwriting; background text needs the PDF text layer (OCR later). |
| 3 **Lasso, ink only** | Lassoed ink → LaTeX. |

**Priority for the test build:** the button, the mode menu and mode 3 working end to end. Modes 1 and 2 may be stubbed/behind a flag but are part of this design.

### Confidence
`LatexDecoder` returns `Recognition(ids, meanProb, meanLogProb)`: `meanProb` = mean softmax probability of the chosen tokens, `meanLogProb` = `Σ log p / n` (n = generated tokens incl. `</s>`). Observed on the synthetic fixtures: a clean "x²+1"-like formula 1.00; junk (lines, dots) 0.43-0.79; so a first threshold of **meanProb ≥ 0.9** for continuous suggestions is plausible, to be tuned on real handwriting (do not trust synthetic numbers).

### Where continuous mode would hook
Pen-up events in the canvas input path. A small `ContinuousWatcher` in `mathrec` receives "stroke committed" notifications (one call from the stroke-commit point in `InteractionController`/`InfiniteInteraction`, behind a flag), debounces, takes the **strokes added since the last suggestion within a window around the newest stroke** (union bbox grown by ~1 line height, strokes sorted by z-order), runs the same recogniser off the main thread, and posts a suggestion state that a small composable (in `mathrec`) draws. Accept inserts a text box/LaTeX item through the existing item-insertion path; ignoring it discards it. Not implemented.

### Background text layer (mode 2)
Source: the PDF page text layer from the already-bundled PdfBox-Android (`pdfbox-android`) / pdfium page text: take the text runs whose bounds intersect the lasso bbox, in reading order, and prepend/append them as plain text to the recognised LaTeX (separated by a space or as a `\text{…}` run). It is concatenated *outside* the model (the model only sees ink). If the page has no text layer: nothing added (OCR later). Not implemented.

## 2. Style rule (user)
Follow xnotes' existing style (naming, architecture, Kotlin idioms, UI patterns) unless a clearly better style exists for new code. Keep the feature in its own package `com.xnotes.mathrec` and touch upstream files **only at minimal hook points** (button registration, mode menu, lasso-selection callback, gradle deps). A reviewer must not need to walk through many small changes across upstream files. §8 lists every touched upstream file.

## 3. What xnotes gives us (explored)
- `core/model/Stroke.kt`: samples in parallel primitive arrays + per-stroke double origin; `xAt(i)`, `yAt(i)`, `pAt`, `tAt`, `sampleCount`. Doubles in page-local content px, Y down. Resize/rotate is baked into samples.
- **Drawing order:** no creation counter/timestamp found cheaply (`tAt` is per-stroke, 0 for non-speed pens). Use **z-order = index in `page.items` / `document.items`** (v1, per manager). If a creation counter turns up later, prefer it.
- Eraser: `Stroke.cuts` ignored in v1 (known limitation).
- Selection: infinite canvas `core/infinite/CanvasSelection.items`; paged `canvas/InteractionController.selection` (private, `.item`) via `ui/Editor.controller`. Take `item is Stroke`, skip HIGHLIGHTER/eraser/shapes/empty.
- Toolbar: `core/tools/ToolbarLayout.kt` (`ToolbarItem` enum incl. `LASSO`, default layouts), `core/tools/Tool.kt`, `ui/Toolbar.kt` / `ui/InfiniteToolbar.kt` (render), `ui/ToolMenu.kt` + `ui/ToolPopupHost.kt` (per-tool popups on long-press), `ui/ToolbarCustomizer.kt`. The selection action bar is `ui/CanvasMenus.kt` (`SelectionMenu`). **Next session must read these before choosing the minimal hook** (the AI-lasso is best modelled as a `Tool` with its own `ToolbarItem`, reusing the lasso gesture and calling a `mathrec` callback with the selected strokes instead of showing the selection bar).
- Build: Kotlin 2.2, JVM 17, minSdk 26, version catalog, JUnit 4 in `app/src/test/java`. Android unit-test classpath has **no `javax.imageio`** (tests read PNGs with a tiny reader).

## 4. Package layout (`app/src/main/java/com/xnotes/mathrec/`)
| File | Status | Role |
|---|---|---|
| `CvDraw.kt` | done | port of OpenCV 5.1.0 `drawing.cpp`: ThickLine, LineAA, FillConvexPoly, EllipseEx/ellipse2Poly, clipLine (Apache-2.0 header) |
| `StrokeColourRenderer.kt` | done | `InkStroke`, `RgbImage`, `render_eval(color=True)` incl. `stroke_features`/`feature_color`, NumPy float32 semantics + pairwise `np.sum` |
| `PilResize.kt` | done | port of Pillow 13.0.0 `Resample.c` BICUBIC 8-bit (MIT-CMU header) |
| `Preprocessor.kt` | done | `crop_margin` (PIL `L`), fit, black pad, normalise → `FloatArray(3·384·384)` |
| `LatexNormalizer.kt` | done | `hw/normalize.py` + `from_texo` (CANON/TEXO synonyms) |
| `LatexTokenizer.kt` | done | parses `tokenizer.json`, ids → Texo tokens (specials skipped) → LaTeX |
| `LatexDecoder.kt` | done | `MathEncoder`/`MathDecoder` interfaces, greedy + beam (length penalty 0, no grammar), `Recognition` + confidence |
| `NOTICE.md` | done | third-party attributions (OpenCV, Pillow) |
| `OrtMathRecognizer.kt` | todo | ONNX Runtime Android sessions implementing the two interfaces (debug only, release = stub) |
| `ModelLocator.kt` | todo | finds model dir, `NotInstalled(searched)` |
| `MathRecController` + UI (button, mode menu, result sheet, suggestion chip) | todo | compose, in `mathrec` |
| `ContinuousWatcher.kt`, background text layer | todo (stub/flag) | §1 |

Pure files have no `android.*` imports (they use `org.json`, which exists on Android and as a test dependency). The ONNX adapter (desktop ORT) currently lives in `EndToEndTest` and shows the two-interface shape (`enc.run`/`dec.run`, last-position logits slice) the Android adapter must copy.

## 5. Inference notes
- Encoder `pixel_values f32[1,3,384,384] → f32[1,144,384]`; decoder `input_ids i64[1,T], encoder_hidden_states → logits f32[1,T,687]`; no KV cache; greedy: ids=[0], ≤255 steps, `argmax(logits[0,T-1])`, stop at `</s>`=2. Reproduced exactly on all fixtures (§6).
- `<unk>` (id 3) is a *special* token in `tokenizer.json`, so Python `skip_special_tokens=True` **drops** it; `LatexTokenizer` does the same (the earlier idea of showing `?` is not followed, to stay identical to Python).
- Beam: implemented generically (HF-like, length_penalty 0). Not compared with Python (no beam fixtures) and without the brace-grammar logits processor of `hw/decode.py`; eval used beam 4 per the report, the app starts with greedy. Port the grammar if quality needs it.
- Android: ORT `createSession(path)`; threads `min(4, cores)`; run on `Dispatchers.Default`; one `OrtEnvironment` + 2 sessions.

## 6. Parity results (this session)
Fixtures: `app/src/test/resources/mathrec/` (≈640 KB, 10 synthetic inks, CC0): `line_h, diag_curve, dot, dot_and_line, formula_x2_plus_1, wide, tall, scribble (4 strokes, 300/150/9/2 pts), tiny (extent < 1), circle_offset (+1e5/−5e4 offset)`; per case `.ink.json`, `.png`, `.tensor.f32.gz`, `.json` (ids/texo/latex), plus `tokenizer_cases.json` (10 real outputs + 20 hand-picked + 1 special-in-the-middle).
- **Renderer vs golden PNG (OpenCV 5.1.0 / Pillow 13): byte-identical, 0 of N bytes differ, max |d| = 0 on all 10 cases** (e.g. `line_h` 512x19: 0/29184; `formula_x2_plus_1` 379x204: 0/231948; `scribble` 169x200: 0/101400). Level A reached; no tolerance used.
- **Preprocess vs golden tensor: 0 of 442368 floats differ, max |d| = 0** on all 10 cases, both from the golden PNG and from ink (full ink→tensor chain).
- **Tokenizer/normaliser:** `from_texo` equals Python on all 31 fixture cases; `decode` with the real `tokenizer.json` equal too (test skipped without the model dir).
- **E2E (desktop ORT 1.32.0, fp16 model):** token ids and LaTeX equal Python greedy on all 10 fixtures (e.g. `formula_x2_plus_1` → `X^{2}+1`, meanProb 1.000; junk inks decode to junk like `:`/`\overline{}` with meanProb 0.43-0.79). The synthetic strokes are not real handwriting, so the LaTeX itself is meaningless; only the parity matters.
- Caveats: `np.arctan2` float32 is replaced by double `atan2` rounded to float (no mismatch seen; a rare 1-level colour difference at a truncation boundary is theoretically possible); `SinTable` is computed as `float32(round(sin(k°), 7))` (verified equal to OpenCV's table for all 451 entries); `ThickLine`'s `shift == 0` clipping and non-AA branches are not ported (unused with `shift = 4`).

## 7. Model delivery (weights never committed or bundled)
- Per manager: **weights are not embedded in the APK**. Dev path: `adb push …/{encoder_fp16,decoder_fp16}.onnx tokenizer.json /sdcard/Android/data/<appId>/files/mathrec/` (app also checks `filesDir/mathrec/`; `decoder_int8.onnx` fallback). Optional debug-only Gradle copy task (property `mathrec.modelDir`) is allowed but not required.
- Absent model → `NotInstalled(searchedPaths)`, UI message with the path; ORT is not even loaded.
- ONNX Runtime (per manager): `debugImplementation("com.microsoft.onnxruntime:onnxruntime-android")` + `src/debug`/`src/release` source sets with a release stub, so the F-Droid release build is untouched. Desktop ORT 1.32.0 is already in as `testImplementation` (catalog key `onnxruntime-desktop`); use the matching `onnxruntime-android` version.
- `.gitignore` additions needed when UI work starts: `*.onnx`.

## 8. Upstream files touched
**This session (2, build files only):**
- `gradle/libs.versions.toml`: `onnxruntime = "1.32.0"` version and `onnxruntime-desktop` library entry (test-only).
- `app/build.gradle.kts`: one line `testImplementation(libs.onnxruntime.desktop)`.

**Planned for the next session (keep to these):** `ToolbarLayout.kt`/`Tool.kt` (new tool + toolbar item), the toolbar render files (`Toolbar.kt`/`InfiniteToolbar.kt`, icon + badge hook), `ToolPopupHost`/`ToolMenu.kt` (mode menu entry), the two editors (`Editor.kt`, `InfiniteEditor.kt`: lasso-selection callback → `mathrec`), `strings.xml`, `app/build.gradle.kts` (ORT debug dep + source sets), `.gitignore`. Target ≤ ~60 lines outside `mathrec`; list them in the PR description as a rebase map.

## 9. Open questions (not resolved)
1. **Licence:** AGPL-3.0 Texo upstream vs the exported ONNX weights loaded by an MIT app; CC BY-NC-SA (MathWriting) derivatives; ORT AAR third-party notices. Weights are not shipped in this test build; the legal question stays open.
2. Drawing order = z-order (accepted for v1).
3. Does the training data come from OpenCV 4.x? The port matches OpenCV **5.1.0** exactly; if training renders used 4.x AA, the app should be checked against them (render the same ink with 4.x and diff).
4. Greedy vs beam4+grammar: which gives better results on real handwriting.
5. Confidence threshold for continuous mode: tune on real ink.
6. Eraser cuts and `straight` strokes ignored in v1.

## 10. Verify commands
```
cd /workspace/handwriter && .venv/bin/python tools/golden_for_android.py --out /workspace/xnotes-android-handwriting/app/src/test/resources/mathrec   # regenerate fixtures
cd /workspace/xnotes-android-handwriting && . /home/box/android-sdk/env.sh
./gradlew testDebugUnitTest --tests 'com.xnotes.mathrec.*' --console=plain     # mathrec tests (e2e + vocab-based decode skipped if no model dir)
MATHREC_MODEL_DIR=/workspace/xnotes-model/v5-colour ./gradlew testDebugUnitTest --tests 'com.xnotes.mathrec.*' -i   # same dir is the default
./gradlew testDebugUnitTest --console=plain                                     # whole suite
```
Reference sources used for the ports: `/workspace/xnotes-claude-logs/refs/{drawing.cpp (OpenCV 5.1.0), Resample.c (Pillow 13.0.0)}`.

## 11. Next steps
1. Read the toolbar/ToolMenu/lasso code (§3), pick the minimal hook, add the "AI lasso" tool with icon + mode badge and the 3-entry mode menu (+ include-background toggle), persisting the mode.
2. `ModelLocator` + `OrtMathRecognizer` (Android ORT, debug only) + release stub; `MathRecController` running `toInk()` → render → preprocess → greedy off the main thread; result sheet with copy (and optional LaTeX preview via the bundled `latex-*` library).
3. Mode 3 end to end on device with real handwriting; timings. Then stub/flag modes 1 and 2 as designed above.
4. NOTICE/README section, `.gitignore`, and the PR rebase map.
