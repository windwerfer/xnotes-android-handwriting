# Handoff: handwritten-math to LaTeX ("AI lasso")

Branch `handwriting-latex-test`. Rules and the verify command: `AGENTS.md`. Decisions: `docs/agents/decisions.md`. Tests: `docs/agents/testing.md`. Model: `MODELS.md`. Companion project (read-only reference): `/workspace/handwriter` (Python training + export).

## Status
S1 design done, S2 core done, S3 restructure done, **S4 UI + Android wiring done for mode 3 ("Lasso, ink only")**, untested on a device. **S5 canvas and S6 CI done; S7 Replace/Restore (formula replaces ink, restorable) done, untested on a device.** **Next:** run on a phone (`docs/agents/try-on-phone.md`), then modes 1 and 2, infinite canvas, insert-as-note.

## S1: design

### Goal and UX spec (user)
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
Pen-up events in the canvas input path. A small `ContinuousWatcher` in `:ailasso:android` receives "stroke committed" notifications (one call from the stroke-commit point in `InteractionController`/`InfiniteInteraction`, behind a flag), debounces, takes the **strokes added since the last suggestion within a window around the newest stroke** (union bbox grown by ~1 line height, strokes sorted by z-order), runs the same recogniser off the main thread, and posts a suggestion state that a small composable (in `:ailasso:android`) draws. Accept inserts a text box/LaTeX item through the existing item-insertion path; ignoring it discards it. Not implemented.

### Background text layer (mode 2)
Source: the PDF page text layer from the already-bundled PdfBox-Android (`pdfbox-android`) / pdfium page text: take the text runs whose bounds intersect the lasso bbox, in reading order, and prepend/append them as plain text to the recognised LaTeX (separated by a space or as a `\text{…}` run). It is concatenated *outside* the model (the model only sees ink). If the page has no text layer: nothing added (OCR later). Not implemented.

### Style rule (user)
Follow xnotes' existing style (naming, architecture, Kotlin idioms, UI patterns) unless a clearly better style exists for new code. Keep the feature in its own package `com.xnotes.ailasso` (`:ailasso:*` modules) and touch upstream files **only at minimal hook points** (button registration, mode menu, lasso-selection callback, gradle deps). A reviewer must not need to walk through many small changes across upstream files. The S3 section lists every touched upstream file.

### What xnotes gives us (explored)
- `core/model/Stroke.kt`: samples in parallel primitive arrays + per-stroke double origin; `xAt(i)`, `yAt(i)`, `pAt`, `tAt`, `sampleCount`. Doubles in page-local content px, Y down. Resize/rotate is baked into samples.
- **Drawing order:** no creation counter/timestamp found cheaply (`tAt` is per-stroke, 0 for non-speed pens). Use **z-order = index in `page.items` / `document.items`** (v1, per manager). If a creation counter turns up later, prefer it.
- Eraser: `Stroke.cuts` ignored in v1 (known limitation).
- Selection: infinite canvas `core/infinite/CanvasSelection.items`; paged `canvas/InteractionController.selection` (private, `.item`) via `ui/Editor.controller`. Take `item is Stroke`, skip HIGHLIGHTER/eraser/shapes/empty.
- Toolbar: `core/tools/ToolbarLayout.kt` (`ToolbarItem` enum incl. `LASSO`, default layouts), `core/tools/Tool.kt`, `ui/Toolbar.kt` / `ui/InfiniteToolbar.kt` (render), `ui/ToolMenu.kt` + `ui/ToolPopupHost.kt` (per-tool popups on long-press), `ui/ToolbarCustomizer.kt`. The selection action bar is `ui/CanvasMenus.kt` (`SelectionMenu`). **Next session must read these before choosing the minimal hook** (the AI-lasso is best modelled as a `Tool` with its own `ToolbarItem`, reusing the lasso gesture and calling a `AiLasso` callback with the selected strokes instead of showing the selection bar).
- Build: Kotlin 2.2, JVM 17, minSdk 26, version catalog, JUnit 4 in `app/src/test/java`. Android unit-test classpath has **no `javax.imageio`** (tests read PNGs with a tiny reader).

### Planned hook points for S4
`ToolbarLayout.kt`/`Tool.kt` (tool + toolbar item), `Toolbar.kt`/`InfiniteToolbar.kt` (icon + badge), `ToolPopupHost`/`ToolMenu.kt` (mode menu), `Editor.kt`/`InfiniteEditor.kt` (lasso-selection callback to `AiLasso`), `strings.xml` (prefer strings inside `:ailasso:android`). Target at most ~60 lines outside `ailasso`; list them in the PR description as a rebase map.

## S2: pure-JVM core (bit-exact)

Renderer (OpenCV 5.1.0 port), preprocessing (Pillow 13.0.0 resize), tokenizer/normaliser, greedy/beam decoder with confidence. Package was `com.xnotes.mathrec` in `:app`; now `com.xnotes.ailasso.core` (S3).

### Inference notes
- Encoder `pixel_values f32[1,3,384,384] → f32[1,144,384]`; decoder `input_ids i64[1,T], encoder_hidden_states → logits f32[1,T,687]`; no KV cache; greedy: ids=[0], ≤255 steps, `argmax(logits[0,T-1])`, stop at `</s>`=2. Reproduced exactly on all fixtures (see the parity results below).
- `<unk>` (id 3) is a *special* token in `tokenizer.json`, so Python `skip_special_tokens=True` **drops** it; `LatexTokenizer` does the same (the earlier idea of showing `?` is not followed, to stay identical to Python).
- Beam: implemented generically (HF-like, length_penalty 0). Not compared with Python (no beam fixtures) and without the brace-grammar logits processor of `hw/decode.py`; eval used beam 4 per the report, the app starts with greedy. Port the grammar if quality needs it.
- Android: ORT `createSession(path)`; threads `min(4, cores)`; run on `Dispatchers.Default`; one `OrtEnvironment` + 2 sessions.

### Parity results (this session)
Fixtures: `ailasso/core/src/test/resources/golden/` (≈640 KB, 10 synthetic inks, CC0): `line_h, diag_curve, dot, dot_and_line, formula_x2_plus_1, wide, tall, scribble (4 strokes, 300/150/9/2 pts), tiny (extent < 1), circle_offset (+1e5/−5e4 offset)`; per case `.ink.json`, `.png`, `.tensor.f32.gz`, `.json` (ids/texo/latex), plus `tokenizer_cases.json` (10 real outputs + 20 hand-picked + 1 special-in-the-middle).
- **Renderer vs golden PNG (OpenCV 5.1.0 / Pillow 13): byte-identical, 0 of N bytes differ, max |d| = 0 on all 10 cases** (e.g. `line_h` 512x19: 0/29184; `formula_x2_plus_1` 379x204: 0/231948; `scribble` 169x200: 0/101400). Level A reached; no tolerance used.
- **Preprocess vs golden tensor: 0 of 442368 floats differ, max |d| = 0** on all 10 cases, both from the golden PNG and from ink (full ink→tensor chain).
- **Tokenizer/normaliser:** `from_texo` equals Python on all 31 fixture cases; `decode` with the real `tokenizer.json` equal too (test skipped without the model dir).
- **E2E (desktop ORT 1.32.0, fp16 model):** token ids and LaTeX equal Python greedy on all 10 fixtures (e.g. `formula_x2_plus_1` → `X^{2}+1`, meanProb 1.000; junk inks decode to junk like `:`/`\overline{}` with meanProb 0.43-0.79). The synthetic strokes are not real handwriting, so the LaTeX itself is meaningless; only the parity matters.
- Caveats: `np.arctan2` float32 is replaced by double `atan2` rounded to float (no mismatch seen; a rare 1-level colour difference at a truncation boundary is theoretically possible); `SinTable` is computed as `float32(round(sin(k°), 7))` (verified equal to OpenCV's table for all 451 entries); `ThickLine`'s `shift == 0` clipping and non-AA branches are not ported (unused with `shift = 4`).

## S3: restructure into modules (this session)

- `:ailasso:core` (pure JVM) and `:ailasso:android` (Android library, stub `AiLasso`), `:app` depends on `:ailasso:android`. See AGENTS.md for the map.
- New in core: `InkStroke(points: List<InkPoint>)` (own type), `Recognizer` + `RecognitionInput/Result`, `PipelineRecognizer`, `OnnxRecognizer` (ORT Java API, desktop jar `compileOnly`), `FakeRecognizer`, `ModelBundle` (URL placeholder + pinned hashes), `MiniJson` (replaces `org.json` in main code).
- CLI: `./gradlew :ailasso:core:recognize --args="strokes.json out.png [modelDir]"` (own `cli` source set).
- Golden fixtures moved to `ailasso/core/src/test/resources/golden/`, PNG hashes in `png.sha256`, asserted by `GoldenManifestTest`.
- ktlint (`intellij_idea` style) on the ailasso modules.
- Agent docs: AGENTS.md, CLAUDE.md (one line; **note: `CLAUDE.md` is listed in the upstream `.gitignore`, so it needs `git add -f` or a `!CLAUDE.md` rule**), docs/agents/*, MODELS.md.

### Upstream files touched (all marked `AILASSO hook`)
| File | Why |
|---|---|
| `settings.gradle.kts` | include `:ailasso:core`, `:ailasso:android` |
| `build.gradle.kts` | declare android-library, kotlin-jvm, ktlint plugins (`apply false`) |
| `gradle/libs.versions.toml` | ktlint plugin version, plugin aliases, `onnxruntime-android`, `kotlinx-coroutines-core` (S2 already added `onnxruntime-desktop`) |
| `app/build.gradle.kts` | `implementation(project(":ailasso:android"))`; removed S2's `testImplementation(libs.onnxruntime.desktop)` (moved to core) |
| `app/build.gradle.kts` (later) | debug only: arm64-v8a packaging (`androidComponents` block) and app id suffix `.windwerfer.debug` |
| `app/src/debug/res/values/strings.xml` (new, debug source set) | debug launcher label "xnotes AI (test)" |
| `.gitignore` | `*.onnx` |

Removed from `:app`: all `com.xnotes.mathrec` sources, tests and fixtures (moved, not deleted).

## S4: UI + Android wiring (mode 3 end to end)

### What exists
- **Button:** `ToolbarItem.AI_LASSO` (paged toolbar, default right after the lasso; stored bars get it appended after the insert-space item). Icon `ic_ai_lasso` (lasso loop + "AI"), mode badge (number 1-3). Tap = arms xnotes' lasso tool in AI mode; tap again while armed = mode menu (`ToolMenu`, the xnotes pattern; D16). The gliding circle moves under the AI button, the plain lasso button reads inactive meanwhile.
- **Flow:** lasso gesture (xnotes' own) -> `InteractionController.endLasso` -> `AiLasso.onLasso(XnotesInk.fromSelection(...))` (ink is not selected) -> `ResultPresenter` runs `Recognizer.recognize` on `Dispatchers.Default` -> result dialog: rendered preview (`com.hrm.latex` `Latex`, already an app dependency), selectable LaTeX, confidence, ms, stroke count, Copy LaTeX / Close.
- **Model-missing dialog** (library, strings in `ailasso/android/src/main/res/values/strings.xml`): release page link (selectable, tap opens browser, Copy link), Import model file (SAF `OpenDocument`), license note, **Get AI model directly** (debug builds only), progress and mapped errors.
- **Model install:** `ModelInstaller`/`ModelStore` (core, D12), `ModelSetup` (stream -> temp zip -> install). Details in MODELS.md.
- **Recogniser:** `RecognizerHost` opens `OnnxRecognizer` lazily once (threads `min(4, cores)`, greedy; beam is `RecognitionInput.beams`, not exposed in the UI). Debug builds: "Use fake recogniser" switch in the mode menu (D18). Release: no ORT, fails with "engine not included" (D15).
- **Debug-only network:** `ailasso/android/src/debug/AndroidManifest.xml` adds INTERNET; release manifest has none (D14).

### Hooks designed for the unfinished modes
- **Mode 1 Continuous:** `PauseDetector` (pure, tested with a fake clock) is the debounce. Still to do: one call from the stroke-commit point of `InteractionController` (behind `AiLasso.mode == CONTINUOUS`) -> `strokeCommitted(now)`/`penDown(now)`; a coroutine polls `delayUntilDue`, collects the strokes added since the last suggestion near the newest one (see S1), calls the same `Recognizer`, and a new `AiDialog`/chip state shows a tap-to-accept suggestion when `confidence >= 0.9`. Set `AiMode.CONTINUOUS.implemented = true` to enable it in the menu.
- **Mode 2 Lasso + background:** `AiLasso.onLasso` takes only ink today. Add a second argument `backgroundText: String?` filled by an `:app` helper from the PDF text layer (`platform/PdfText.kt`) for the lasso bbox; the presenter concatenates it outside the model. Not wired because PdfText needs the page's PDF object and a rect-to-runs API that is not a one-liner; set `AiMode.LASSO_BACKGROUND.implemented = true` when done.
- **Infinite canvas:** done in S5.
- **Insert as note:** not done; no simple item-insertion API was used (Copy LaTeX only).

### Upstream files touched in S4 (each line marked `AILASSO hook`)
| File | Why |
|---|---|
| `app/.../core/tools/ToolbarLayout.kt` | new `ToolbarItem.AI_LASSO`, its insertion anchor and place in `DEFAULT` |
| `app/src/test/.../ToolbarLayoutTest.kt` | the default section 3 list now includes `AI_LASSO` |
| `app/.../ui/Toolbar.kt` | render the item; glide circle key while AI is armed; lasso button inactive while AI owns the lasso; plain lasso tap disarms AI |
| `app/.../ui/Labels.kt` | label of the new item (string lives in `:ailasso:android`) |
| `app/.../ui/ToolbarCustomizer.kt` | icon of the new item in the customiser |
| `app/.../canvas/InteractionController.kt` | `endLasso`: hand the lassoed strokes to `AiLasso` instead of selecting them |
| `gradle`, manifest | none new in S4 beyond S3; the INTERNET permission is in the library's debug manifest |

New files in `:app` (not edits): `app/src/main/java/com/xnotes/ailasso/{AiLassoToolbarItem,XnotesInk}.kt`, `app/src/test/java/com/xnotes/ailasso/XnotesInkTest.kt`.

## S5: AI lasso on the infinite canvas

### What changed
- `ToolbarItem.AI_LASSO` is now in `CANVAS_ITEMS` and in `CANVAS_DEFAULT` (right after the lasso). `InfiniteToolbar` renders the same `AiLassoToolbarItem` (arming via `editor.armTool(Tool.LASSO)`), moves the glide circle under it while armed, shows the plain lasso inactive meanwhile and disarms AI on a plain lasso tap (mirrors the paged bar).
- `InfiniteInteraction.endLasso`: with AI armed and a non-empty lasso, the lassoed items go to `AiLasso.onLasso(XnotesInk.fromCanvasItems(members, candidates))` and are not selected. Empty lasso behaves as before.
- Adapter: `XnotesInk.fromCanvasItems(members, zOrdered)`: same `Stroke` class as on pages, so `toInk` is shared; coordinates are canvas content space (the renderer normalises scale), drawing order = z-order of the `itemsIn` list (back to front), highlighter/non-stroke items skipped (D2 rules).
- Stored bars: `insertMissing` tries the insert-space anchor first and, for `AI_LASSO` only, falls back to the lasso, so stored canvas bars (no insert-space) get the button after the lasso; paged stored bars are unchanged. See D20.
- Tests: `ToolbarLayoutTest` (canvas default placement, stored canvas bar migration), `XnotesInkTest.canvasItemsKeepZOrderAndSkipNonInk`.

### Upstream files touched in S5 (each marked `AILASSO hook`)
| File | Why |
|---|---|
| `app/.../core/tools/ToolbarLayout.kt` | `AI_LASSO` in `CANVAS_ITEMS` and `CANVAS_DEFAULT`; lasso fallback anchor for stored bars |
| `app/.../ui/InfiniteToolbar.kt` | render the item; glide key; lasso button inactive while AI owns the lasso; plain lasso tap disarms AI |
| `app/.../ui/InfiniteInteraction.kt` | `endLasso`: hand the lassoed strokes to `AiLasso` instead of selecting |
| `app/src/test/.../ToolbarLayoutTest.kt` | two new canvas tests |

`XnotesInk.kt` and `XnotesInkTest.kt` are our own files (extended). Not verifiable without a device: the button, gesture and sheet on the canvas, and that lasso coordinates in a zoomed/panned canvas come out right (only unit-tested).

## Open questions
1. ~~Release asset~~ done: `model-v5` release exists, constants and hashes in `ModelBundle`/MODELS.md.
2. **Licence:** AGPL Texo upstream vs ONNX weights loaded by an MIT app; CC BY-NC-SA (MathWriting) derivatives; ORT AAR third-party notices. Weights are not shipped; the legal question stays open.
3. Drawing order = z-order (accepted for v1, D2).
4. Does the training data come from OpenCV 4.x? The port matches **5.1.0** exactly; if training used 4.x AA, render the same ink with 4.x and diff.
5. Greedy vs beam4+grammar on real handwriting (beam is implemented without the brace-grammar processor of `hw/decode.py`).
6. Confidence threshold for continuous mode (first guess meanProb >= 0.9), tune on real ink.
7. Eraser cuts and `straight` strokes ignored in v1.
8. Release builds: ORT is `debugImplementation` only; release recognition fails with "engine not included" (D15). Decide: ship ORT in release (~20 MB native, F-Droid) or keep the feature debug-only.
10. Mode menu opens on a second tap, not long-press (D16); add a long-press to the shared `ToolbarIcon` if the user wants it literally.
11. Persist settings in xnotes' own `Settings.kt`? Now a separate `ailasso` SharedPreferences (D17).
9. `:ailasso:android:lintDebug` and `:app:minifyReleaseWithR8` pass (checked once in S3), but neither is part of the verify command.

## S6 CI-signed test APK
- `.github/workflows/ailasso-test-apk.yml` (new, this branch only): on push to `handwriting-latex-test` (and `workflow_dispatch`, which GitHub only offers once the file is on the default branch) it builds the arm64 debug APK, signs it with the MirrorWire release key from the Actions secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEYSTORE_ALIAS`, `KEY_PASSWORD` (decoded as in MirrorWire's build.yml), fails unless the certificate SHA-256 is `4757b5b651b55f9f8e74f0f1202f0f367a0d16d2d74c46a9bf801c9bee5acaca`, checks app id / arm64 / no telemetry provider, and replaces `xnotes-ailasso-debug-arm64.apk` on the pre-release `ailasso-test-1`. Without `KEYSTORE_BASE64` it fails instead of publishing a debug-key APK.
- `app/build.gradle.kts`: `AILASSO hook` signing config `ailassoTest`, created only when `AILASSO_KEYSTORE` is set (with `AILASSO_KS_PASS`, `AILASSO_KEY_ALIAS`, `AILASSO_KEY_PASS`) and used by the debug build type. Unset = Android debug key, so local builds and tests are unchanged.
- Commits whose message contains `[skip ci]` do not trigger the workflow.


## S7: Replace / Restore ink (step 1 of the formula-object series)

### What the user gets
After a recognition the result sheet has **Replace**. The lassoed strokes disappear and the recognised formula is drawn in their place, in the ink's colour, in both document modes (paged notes and the infinite canvas). It is an ordinary picture object: select it, move it, resize it, copy it, delete it. Selecting it on its own shows **Restore ink** in the selection bar; that removes the formula and brings the strokes back where the formula now stands. Replace and Restore are each one undo step (xnotes' `core/history`). Nothing else changed: Copy LaTeX / Close, and a lasso with no Replace tap, behave as before.

### Design
- **Object type: `ImageItem`** (D21). xnotes has a LaTeX-capable `TextItem` (math runs), but the infinite canvas has no text items at all (`CanvasCodec` drops them and the GL scene cannot draw them), so a text item cannot serve both modes. `ImageItem` is selectable, movable, resizable, exportable, saved and drawn by the GPU canvas in both modes already. The picture is a transparent PNG made by xnotes' own renderer (`MathRendering.formulaBitmap`, i.e. `io.github.huarangmeng:latex-*`, **MIT** per the POMs of latex-base / latex-parser / latex-renderer 1.5.0) in display style, 3 px per content px, longest side clamped to 256..2048 px; no new renderer. Files go to `cacheDir/ailasso/formulas` (wiped once per process; the saved note keeps its own copy in the bundle).
- **Placement rule** (`FormulaPlacement.fit`, D21): uniform scale to the largest size that fits inside the *ink bounding box* (union of the strokes' `bounds()`, not the lasso loop), centred on it. A one-line formula is therefore about as tall as the handwriting was, a wide one as wide. A degenerate box (dot, flat line) is limited by its other side only; with neither, natural size. Colour = first stroke's ink colour, alpha forced opaque.
- **Hidden ink = parked inside the formula** (D22). The strokes leave the page/canvas item list and live in `ImageItem.formula: FormulaLink(data, ink)`. Everything that renders, hit-tests, selects, erases, exports (PDF/image), thumbnails or searches reads the item list, so none of it can see hidden ink and **no per-feature hidden flag had to be added to any of them**. The strokes are the real `Stroke` objects (all pen data, cuts, colour), not ids: xnotes has no stable item ids (only per-save glue ids) and an id needs something to point at, and merging/re-recognising (step a) needs the geometry anyway. The swap is `core.Exchange` (pure JVM, generic over an `ItemSpace`): out-items leave, in-items enter at the topmost removed slot; `backward` puts every out-item back at its recorded slot, so undo is exact. Replace = `Exchange(ink -> [formula])`, Restore = `Exchange([formula] -> ink)`; `ReplaceInk` / `RestoreInk` wrap them as xnotes `Command`s (`touched()` reports page regions for the paged repaint; the canvas goes through `InfiniteDocument`, so its index and GPU buffers follow). Restore maps the ink from `placed` (where the formula was put) to the formula's current rect (`FormulaPlacement.mapping`), so a moved or resized formula gives back ink in the same place relative to it; undo restores the strokes' geometry from snapshots. A rotated picture's angle is ignored by Restore.
- **Data model** (`FormulaReplacement`, `:ailasso:core`, JSON via `toJson`/`fromJson`): `version` (schema, now 1), `latex` (shown), `recognizedLatex` + `confidence` (the recogniser's original answer, never overwritten by edits), `alternatives: List<{latex, score}>` (beam top-k, empty today; `ResultState.Done.alternatives` already carries it to Replace), `placed` box. `edited` = `latex != recognizedLatex`. The hidden strokes are the second half of the link (`FormulaLink`, `:app`, because `Stroke` is an xnotes type).
- **Upstream hook shape:** the editors call two functions of `com.xnotes.ailasso.AiHooks` (`pagedLasso` / `canvasLasso` at the lasso, `pagedRestore` / `canvasRestore` from the selection bar); everything else is new files.

### Format change (D23)
Image items of a replaced formula carry two **additive** keys, in both `DocumentCodec` (paged) and `CanvasCodec` (canvas): `"formula"`: the `FormulaReplacement` JSON as a string (like xnotes' own `"flow"` string), and `"formula_ink"`: an array of stroke objects in the normal stroke format. Plain pictures write neither, so old documents read and write unchanged and no manifest version changed. A build **without** this feature skips both keys (`else -> skipValue()`): the formula still shows as an ordinary picture and everything else loads; the hidden ink is not loaded and is **dropped the next time that build saves** (the picture stays). Unreadable `formula` JSON, or an empty ink array, loads as a plain picture. Cutting a formula with Insert space (room cut) or cropping it makes new plain pictures (no link); both are undoable.

### Design for the next steps (not built; the model is ready)
All three edit options are icons next to "Restore ink" in the `SelectionMenu` formula block (`CanvasMenus.kt`, `if (formula != null)`), each leading to the **same new command `UpdateFormula`** (swaps the item's picture file + rect + `FormulaReplacement` [+ ink for a]; one undo step; `FormulaReplacer.build` already makes the picture from LaTeX).
- **(a) Draw over:** with the AI tool armed, strokes drawn over a formula's rect (or an explicit icon) are collected, merged with `link.ink` (hidden ink first, in z order; first map the hidden ink with `placed -> rect` and set `placed = rect` so both sets share coordinates), re-recognised with the same `Recognizer`, and the result replaces `recognizedLatex`, `confidence`, `alternatives` and `latex`. A **scratch-out gesture** over the formula reuses xnotes' scribble detection (`core/stroke/Scribble.kt`, the `onScribbleErase` path) and removes the hidden strokes it touches, then re-recognises; no strokes left = remove the formula. Needs the new strokes to be taken out of the item list as in Replace (same `Exchange`).
- **(b) Alternatives:** `RecognitionInput.beams = k` plus `RecognitionResult.alternatives` (beam list from `LatexDecoder`) fill `ResultState.Done.alternatives`, which Replace already stores. An icon opens a list with a rendered preview per candidate (the `Latex` composable of `ResultDialog`); choosing one sets `latex` only (`recognizedLatex` stays).
- **(c) Edit LaTeX:** an icon opens a text field with live preview; applying sets `latex` (so `edited` becomes true) and re-renders.

### Upstream files touched in S7 (each line marked `AILASSO hook`)
| File | Why |
|---|---|
| `core/model/ImageItem.kt` | field `formula: FormulaLink?` (the link to the hidden ink) |
| `core/model/Clone.kt` | `deepCopy` of an image copies the hidden ink (pasted twins must not share strokes) |
| `format/DocumentCodec.kt`, `format/CanvasCodec.kt` | write/read the two additive keys (6 small spots each: scratch fields, key parse, pending image, materialise, `writeImage`) |
| `canvas/InteractionController.kt` | `endLasso`: call `AiHooks.pagedLasso` (was `AiLasso.onLasso` directly) |
| `ui/InfiniteInteraction.kt` | new constructor callback `onAiLasso`; `endLasso` calls it (was `AiLasso.onLasso`) |
| `ui/InfiniteEditor.kt` | passes `onAiLasso`; `selectedFormula` / `restoreSelectedInk` overrides; `aiChanged()` tail |
| `ui/Editor.kt` | `selectedFormula` / `restoreSelectedInk` overrides (paged) |
| `ui/CanvasMenus.kt` | `SelectionMenuHost.selectedFormula` / `restoreSelectedInk` (defaults) and the "Restore ink" button |

New in `:app` (`com.xnotes.ailasso`): `AiHooks`, `FormulaLink`, `FormulaReplacer` (+ `FormulaRenderer`), `MathFormulaRenderer`, `InkSwapCommands` (`ReplaceInk`, `RestoreInk`, `CanvasSpace`). New in `:ailasso:core`: `FormulaReplacement` (+ `Box`, `FormulaAlternative`), `FormulaPlacement` (+ `BoxMap`), `InkSwap.kt` (`ItemSpace`, `ListSpace`, `Exchange`). New in `:ailasso:android`: `ReplaceTarget`; `AiLasso.onLasso(strokes, replaceTarget)`, `AiLasso.formulaDir`; Replace button and error line in `ResultDialog`; strings.

### Tests
JVM: `FormulaReplacementTest` (JSON round trip, escapes, unknown/missing fields, version, malformed), `FormulaPlacementTest`, `ExchangeTest` (hidden = not in the list, exact undo, idempotence, restore order, link integrity) in core; `FormulaReplacerTest` (fit, colour, link contents, null cases, deep copy, highlighter exclusion), `FormulaCommandsTest` (Replace/Restore through the real `History` on a `Page`, undo/redo of both, moved+scaled restore, canvas `InfiniteDocument`), `FormulaCodecTest` (paged and canvas save/reload, plain pictures write no keys, an older reader simulated by renamed keys, broken metadata) in `:app`. Device-only items: `docs/agents/testing.md`.

### Open questions
1. Ink colour on a dark theme: the picture is drawn in the strokes' stored colour; xnotes may display some ink colours inverted on dark paper (not checked), then the formula could look different from the ink it replaced. Needs a device look; the fix would be re-tinting from the LaTeX on theme change (the LaTeX is stored).
2. Pictures are raster (3 px per content px, max 2048 px); a very large zoom on the canvas can look soft. A vector item (SVG asset through xnotes' `SvgReader`) is possible later.
3. Restore from a selection tap only (as asked). A tap with the AI tool armed could offer it too.
