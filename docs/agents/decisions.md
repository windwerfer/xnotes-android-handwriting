# Decisions

**D1 Bit-exact port of the Python render/preprocess.** The model was trained on OpenCV/Pillow renders; ported `drawing.cpp` (OpenCV 5.1.0) and `Resample.c` (Pillow 13.0.0) with float32/int64 semantics, verified byte-identical on all fixtures. Rejected: Android `Canvas`/Bitmap rendering (different antialiasing, not testable on JVM, accuracy loss unknown); tolerance-based comparison (hides drift).

**D2 Drawing order = z-order** (index in `page.items`). xnotes strokes carry no creation counter; the colour channel needs time along the ink. Revisit if a counter appears. Eraser cuts and `straight` strokes are ignored in v1.

**D3 Synthetic fixtures.** Hand-made inks, CC0. Real handwriting would raise privacy/licence questions and adds nothing to parity. Rejected: MathWriting samples (CC BY-NC-SA).

**D4 Weights never committed or bundled.** CC BY-NC-SA weights and AGPL Texo code must not mix with the MIT app/APK. The user installs the ONNX bundle at runtime; only code, hashes and a URL are in the repo. Rejected: bundling in assets (licence, 40 MB APK growth).

**D5 Golden generator stays in the `handwriter` repo.** It needs cv2 5.1.0, Pillow and the model; the app repo only holds its outputs plus a SHA-256 manifest. Rejected: porting the generator (defeats its purpose as independent reference).

**D6 ORT placement: Java API in `:ailasso:core`, `compileOnly` desktop artifact; platform artifact supplied by the consumer.** `ai.onnxruntime.*` is the same on desktop and Android, so one `OnnxRecognizer` serves the CLI, JVM tests and the app, with no second adapter and no abstraction to keep in sync. Desktop jar: `compileOnly` in core, `testImplementation` and the CLI source set. Android: `debugImplementation(onnxruntime-android)` in `:ailasso:android` (release has none yet, so the F-Droid build is unchanged; a consumer proguard rule `-dontwarn ai.onnxruntime.**` covers R8; a release stub or full dependency is a next-session decision). Rejected: ORT implementation in the android module (cannot run in JVM tests/CLI, duplicates the adapter); `api` dependency on the desktop artifact (drags natives into the APK).

**D7 Module split `:ailasso:core` + `:ailasso:android`.** Keeps the recogniser free of Android so it runs under plain JUnit and a CLI in seconds, and keeps upstream edits to a dependency line plus later hook points. Rejected: everything in `:app` (slow tests, large upstream diff); one Android module (no JVM CLI/tests).

**D8 ktlint, `intellij_idea` style, ailasso modules only.** The app sets `kotlin.code.style=official` and has no formatter; `intellij_idea` is ktlint's name for that style (`ktlint_official` rewrote the ported code heavily). Via `org.jlleitschuh.gradle.ktlint`, config in `ailasso/.editorconfig`, so upstream files are never reformatted. Rejected: ktlint on `:app` (huge diff); detekt (not asked, more setup).

**D9 Own JSON reader (`MiniJson`) in core instead of `org.json`.** `org.json` is a platform class on Android but a separate artifact on the JVM; shipping the artifact in the APK shadows platform classes. A ~100-line reader for `tokenizer.json`/strokes has no dependency. Tests still use `org.json` (already in the catalog).

**D10 CLI as a separate `cli` source set.** Uses `java.awt`/`ImageIO`, which must not enter the Android dex of core.

**D11 `Recognizer` is `suspend` but core has no coroutines dependency.** Implementations run blocking inside; the Android layer picks `Dispatchers.Default`. Coroutines are a test dependency only.

**D12 Model install is pure JVM in core (`ModelInstaller`, `ModelStore`).** Zip hash, zip-slip-safe unpack of the eight expected names, `SHA256SUMS` + pinned hashes, temp dir then atomic rename, verification cached by (size, mtime). The Android layer only supplies a stream (`ModelSetup`: SAF or debug download), so the whole flow is tested with small synthetic zips (hashes are constructor parameters for that). Rejected: verify on every tap (hashes 40 MB); trusting the zip's own `SHA256SUMS` alone (an attacker controls both).

**D13 The AI tool is a `ToolbarItem.AI_LASSO` that arms xnotes' own lasso tool plus a flag, not a new `Tool`.** A new `Tool` would need a branch in ~15 exhaustive `when`s and pointer paths in both editors; with the flag, upstream gets one callback in `InteractionController.endLasso` (hand the strokes over instead of selecting) and a button branch. The UI is split because `ToolbarIcon`/`ToolMenu` are `internal` to `:app`: the button and mode menu are new files in `:app` (`com.xnotes.ailasso`), dialogs/state/model setup are in `:ailasso:android`. The stroke adapter (`XnotesInk`) must live in `:app` (the library cannot depend on it); it is the only xnotes-to-`InkStroke` conversion. Both editors since S5 (D20).

**D14 "Get AI model directly" is debug only, via `BuildConfig.DEBUG` of `:ailasso:android` and a debug-source-set manifest with `INTERNET`.** Release has no INTERNET permission and no button; the model-missing dialog there offers only the release-page link and file import. Rejected: a runtime toggle (a release build must be unable to go online).

**D15 Release build has no ONNX Runtime.** `RecognizerHost` turns the resulting `LinkageError` into a clear "engine not included" failure. Shipping ORT in release (~20 MB native, F-Droid) is the user's call; see HANDOFF open questions.

**D16 The mode menu opens on a second tap of the armed AI button, not on long-press.** That is how every configurable xnotes tool opens its menu (`ToolButton`: armed + configurable); a long-press handler would need a change to the shared `ToolbarIcon`. Modes 1 and 2 are listed, disabled, with "coming soon"; `AiMode.implemented` gates them, including a stored value.

**D17 Settings (mode, debug fake flag) live in the feature's own SharedPreferences file `ailasso`**, behind `KeyValueStore`, so xnotes' `Settings.kt` is untouched and the logic is JVM-testable.

**D18 Debug fake recogniser:** a switch in the mode menu, shown only when `BuildConfig.DEBUG`. With it on, the model-missing dialog is skipped and `FakeRecognizer` answers `x^{2}+1` (confidence 0.97).

**D19 No ONNX Runtime telemetry.** The `onnxruntime-android` 1.32.0 AAR auto-starts Microsoft's 1DS telemetry client through a `ContentProvider` (`ai.onnxruntime.TelemetryInitializer`) and requests `ACCESS_NETWORK_STATE` for it. Its Java side collects language tag, time zone, device class (phone/PC), manufacturer/model, a device id derived from `ANDROID_ID`, network cost and power/battery state, and hands them to the native 1DS uploader. We remove the provider and the permission with `tools:node="remove"` in `ailasso/android/src/debug/AndroidManifest.xml` and call `OrtEnvironment.setTelemetry(false)` in `OnnxRecognizer.open`. Release builds contain no ONNX Runtime. Rejected: leaving it on (unexpected network traffic from a notes app).

**D20 Infinite canvas: same item, same facade, one more adapter function.** `ToolbarItem.AI_LASSO` joins `CANVAS_ITEMS` and `CANVAS_DEFAULT` (after the lasso); `InfiniteToolbar` renders the same `AiLassoToolbarItem`; `InfiniteInteraction.endLasso` hands the lassoed items to `AiLasso.onLasso` via `XnotesInk.fromCanvasItems` (same file, same `toInk`). Strokes are the same `Stroke` class in both modes, so only the selection-to-list step differs: content-space coordinates, z-order taken from the `itemsIn` candidate list (back to front). Stored bars: the insertion anchor is the insert-space item (paged), else the lasso (the canvas bar has no insert-space), so stored canvas bars get the button right after the lasso. Rejected: a second adapter file; selecting the items first and reading `CanvasSelection.items` (it expands groups and would clear/restore selection chrome the AI tool must not touch).
