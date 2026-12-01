# Try the AI lasso on a phone

Debug build only (the release build has no ONNX Runtime, see decisions D15).

## 1. Install the debug APK
```
. /home/box/android-sdk/env.sh && ./gradlew :app:assembleDebug --console=plain
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
The app id is `com.xnotes.windwerfer.debug` and the launcher label "xnotes AI (test)" (side by side with any xnotes install). The debug APK is ~68 MB: it packages arm64-v8a only (see the `AILASSO hook` in `app/build.gradle.kts`), so it does not run on x86_64 emulators; release builds keep all ABIs and contain no ONNX Runtime.

## 2. Get the model (pick one)
Tap the **lasso-with-AI** button in the toolbar (right after the lasso, in both the paged editor and the infinite canvas). With no model installed, the model dialog opens:
- **Link and import:** open the release page (tap the link, or "Copy link"), download `handwriter-v5-fp16.zip` on the phone, then **Import model file** and pick it. Progress, then the dialog closes. A wrong file or a damaged zip shows an error.
- **Get AI model directly** (debug builds only): downloads the same asset (37 MB) and installs it.
- **adb push (dev path, no UI):** the app cannot read arbitrary paths, so push the zip somewhere readable and import it with the picker:
  `adb push /workspace/release_v5/handwriter-v5-fp16.zip /sdcard/Download/` then **Import model file**.
- **No model at all:** tap the AI button twice (second tap opens the mode menu) and switch **Use fake recogniser (debug)** on: every lasso answers `x^{2}+1`, which exercises the UI end to end.

The model lives in `files/ailasso/model-v5/` of the app. To start over: Android settings, Apps, xnotes AI (test), Storage, Clear data.

## 3. Test mode 3 (lasso, ink only)
1. Open a note (paged editor) and write a formula with the pen. Repeat step 2-5 later in an infinite-canvas document (zoom/pan the canvas first, and write far from the origin, to check the result is the same). A toolbar layout you customised earlier gets the button right after the lasso (canvas) or after insert-space (paged); if hidden, enable it in the toolbar customiser.
2. Tap the AI button: it highlights and a small badge shows the active mode's number (default **3**, "Lasso, ink only").
3. Draw a loop around the handwriting with the pen. The ink is not selected; a sheet opens: spinner, then the rendered formula, the LaTeX (long-press to select), confidence, time and stroke count.
4. **Copy LaTeX** puts the text on the clipboard; **Close** dismisses. The ink is never changed.
5. Tap the AI button again while armed to open the mode menu (modes 1 and 2 are disabled, "coming soon"). Tap the plain lasso or another tool to leave AI mode.

First recognition loads the model (a few seconds); later ones reuse it. Report: load time, recognition time shown in the sheet, whether the LaTeX is right, and any crash (`adb logcat -s AndroidRuntime`).
