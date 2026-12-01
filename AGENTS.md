# AGENTS.md

## Purpose of this branch
`handwriting-latex-test` adds an **"AI lasso"** tool to xnotes: lasso handwritten maths and get LaTeX back. Ink is only ever replaced by an explicit **Replace** (the strokes are hidden inside the formula object and one tap on Restore ink brings them back; HANDOFF S7). All new code lives in the `ailasso` modules; upstream xnotes is touched only at minimal hook points. Status and design: `HANDOFF.md`. Decisions: `docs/agents/decisions.md`. Tests: `docs/agents/testing.md`. Model: `MODELS.md`.

## Hard rules
- NEVER add your own identity anywhere: no `Co-Authored-By` trailers, no `noreply@anthropic.com`, no "Generated with Claude" lines in commits, PR texts or files. All commits are authored by "Thomas Grok Bot Barth <windwerfer@gmail.com>"; the manager commits. Never push to master, never force-push, never touch git config.
- Licences stay separate: app code MIT; model weights CC BY-NC-SA (MathWriting-derived) are NEVER committed and never bundled in the APK; Texo model code is AGPL (we ship only ONNX graphs + vocab, installed by the user at runtime). Ported OpenCV (Apache-2.0) and Pillow (MIT-CMU) code keeps its attribution headers and `ailasso/core/NOTICE.md`.
- Kill every process you start (gradle/kotlin daemons, test JVMs, emulators): `./gradlew --stop`, then `pgrep -af "gradle|kotlin"`.
- Trace root causes before fixing. If blocked on a decision, stop with `NEED_MANAGER` + question, options, recommendation.

## Module map
| Module | Kind | Role |
|---|---|---|
| `:app` | upstream xnotes | host app; depends on `:ailasso:android` |
| `:ailasso:core` | pure Kotlin/JVM (`com.xnotes.ailasso.core`) | layer 1 + 2 (+ the formula-object model: `FormulaReplacement` JSON, `FormulaPlacement`, `Exchange`): own stroke type, renderer (`CvDraw`, `StrokeColourRenderer`), `PilResize`, `Preprocessor`, tokenizer/normaliser, decoder loop + confidence, `Recognizer` interface, `PipelineRecognizer`, `OnnxRecognizer`, `FakeRecognizer`, `ModelBundle` constants. CLI in `src/cli`. |
| `:ailasso:android` | Android library (`com.xnotes.ailasso`) | layer 3: entry point `AiLasso`, dialogs (model missing, result), `ModelSetup`, `RecognizerHost`, mode/settings, strings, icon, ORT Android dependency (debug only), debug manifest (INTERNET). |

The toolbar button, mode menu, the xnotes-stroke-to-`InkStroke` adapter (`XnotesInk`) and the Replace/Restore glue (`AiHooks`, `FormulaLink`, `FormulaReplacer`, `MathFormulaRenderer`, `InkSwapCommands`) are new files in `:app/src/main/java/com/xnotes/ailasso/` (they need `:app`-internal UI pieces and xnotes types, so they cannot live in the library).

Three layers: (1) ink to model input and tokens to LaTeX, bit-exact with the Python reference; (2) `Recognizer` (ink in, LaTeX + confidence out; real and fake); (3) Android integration. `core` must never import `android.*` or xnotes types.

## Hook-point rule
Every edit to an upstream file carries a `// AILASSO hook: <why>` comment (`#` in TOML). Find them all with `grep -rn "AILASSO hook" --exclude-dir=build .`. Keep them few; the list with reasons is in `HANDOFF.md` (S3 and S4 sections).

## Style
Kotlin official style, enforced by ktlint (`@Composable` functions may be PascalCase) (`intellij_idea` style, `ailasso/.editorconfig`) on the ailasso modules only; fix with `./gradlew :ailasso:core:ktlintFormat :ailasso:android:ktlintFormat`. Files ~200-400 lines, one job each.

## The ONE verify command
```
. /home/box/android-sdk/env.sh && ./gradlew :ailasso:core:test :ailasso:core:ktlintCheck :ailasso:android:ktlintCheck testDebugUnitTest assembleDebug --console=plain
```
Model-dependent tests (`EndToEndTest`, `ModelBundleTest`, the real-zip case of `ModelInstallerTest`) use `/workspace/xnotes-model/...` / `/workspace/release_v5/...` and skip themselves when absent.

## Other commands
- Release compile check (not in the verify command, ~3 min): `./gradlew :app:assembleRelease --console=plain` (unsigned without `keystore.properties`).
- Install on a phone: `docs/agents/try-on-phone.md`.

## Not testable without hardware
Pen/lasso gestures, toolbar rendering, real handwriting quality and the confidence threshold, ORT on a phone (speed, memory, the Android ORT artifact), the release (R8) build with ORT, the SAF import and the debug download, the AI dialogs and toolbar button. Details: `docs/agents/testing.md`. Anything here is "unverified" until run on a device.
