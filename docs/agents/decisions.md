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
