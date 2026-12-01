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

## 4. Replace and Restore ink (both modes)
1. Lasso handwriting with the AI tool as in section 3. When the sheet shows the result, tap **Replace** (next to Copy LaTeX). The ink disappears and the formula is drawn in its place, fitted into the box the handwriting covered, in the ink's colour. If the formula cannot be drawn the sheet says so and the ink stays.
2. The formula is a normal picture: tap it with the selection or lasso tool to select, then move, resize, copy, duplicate or delete it with the usual handles and bar.
3. With the formula selected on its own, the selection bar has a **Restore ink** button (curved-arrow icon, first in the bar). It removes the formula and puts the strokes back, following the formula if you moved or resized it.
4. **Undo / redo** work for both Replace and Restore (one step each).
5. Repeat in a paged note and on the infinite canvas (zoomed, panned, far from the origin). Save, close and reopen the note: the formula is still there and Restore ink still works. Export to PDF or look at the note thumbnail while a formula is in place: only the formula shows, not the hidden ink.
6. Open such a note in an xnotes build without this feature: the formula is an ordinary picture and the hidden ink is lost when that build saves (HANDOFF S7).

Report: how the formula compares in size and colour with the handwriting (also on a dark theme), sharpness when zoomed in, any lag between tapping Replace and the formula appearing, and anything odd after undo/redo.
