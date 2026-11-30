# AGENTS.md

## Purpose of this branch
`handwriting-latex-test` adds an **"AI lasso"** tool to xnotes: lasso handwritten maths and get LaTeX back (a suggestion, ink is never replaced). All new code lives in the `ailasso` modules; upstream xnotes is touched only at minimal hook points. Status and design: `HANDOFF.md`. Decisions: `docs/agents/decisions.md`. Tests: `docs/agents/testing.md`. Model: `MODELS.md`.

## Hard rules
- NEVER add your own identity anywhere: no `Co-Authored-By` trailers, no `noreply@anthropic.com`, no "Generated with Claude" lines in commits, PR texts or files. All commits are authored by "Thomas Grok Bot Barth <windwerfer@gmail.com>"; the manager commits. Never push to master, never force-push, never touch git config.
- Licences stay separate: app code MIT; model weights CC BY-NC-SA (MathWriting-derived) are NEVER committed and never bundled in the APK; Texo model code is AGPL (we ship only ONNX graphs + vocab, installed by the user at runtime). Ported OpenCV (Apache-2.0) and Pillow (MIT-CMU) code keeps its attribution headers and `ailasso/core/NOTICE.md`.
- Kill every process you start (gradle/kotlin daemons, test JVMs, emulators): `./gradlew --stop`, then `pgrep -af "gradle|kotlin"`.
- Trace root causes before fixing. If blocked on a decision, stop with `NEED_MANAGER` + question, options, recommendation.

## Module map
| Module | Kind | Role |
|---|---|---|
| `:app` | upstream xnotes | host app; depends on `:ailasso:android` |
| `:ailasso:core` | pure Kotlin/JVM (`com.xnotes.ailasso.core`) | layer 1 + 2: own stroke type, renderer (`CvDraw`, `StrokeColourRenderer`), `PilResize`, `Preprocessor`, tokenizer/normaliser, decoder loop + confidence, `Recognizer` interface, `PipelineRecognizer`, `OnnxRecognizer`, `FakeRecognizer`, `ModelBundle` constants. CLI in `src/cli`. |
| `:ailasso:android` | Android library (`com.xnotes.ailasso`) | layer 3: UI, model store, dialogs, strings, ORT Android dependency, entry point `AiLasso`. Converts xnotes strokes to `InkStroke`. |

Three layers: (1) ink to model input and tokens to LaTeX, bit-exact with the Python reference; (2) `Recognizer` (ink in, LaTeX + confidence out; real and fake); (3) Android integration. `core` must never import `android.*` or xnotes types.

## Hook-point rule
Every edit to an upstream file carries a `// AILASSO hook: <why>` comment (`#` in TOML). Find them all with `grep -rn "AILASSO hook" --exclude-dir=build .`. Keep them few; the list with reasons is in `HANDOFF.md` (S3 section).

## Style
Kotlin official style, enforced by ktlint (`intellij_idea` style, `ailasso/.editorconfig`) on the ailasso modules only; fix with `./gradlew :ailasso:core:ktlintFormat :ailasso:android:ktlintFormat`. Files ~200-400 lines, one job each.

## The ONE verify command
```
. /home/box/android-sdk/env.sh && ./gradlew :ailasso:core:test :ailasso:core:ktlintCheck :ailasso:android:ktlintCheck testDebugUnitTest assembleDebug --console=plain
```
Model-dependent tests (`EndToEndTest`, `ModelBundleTest`) use `/workspace/xnotes-model/...` and skip themselves when it is absent.

## Not testable without hardware
Pen/lasso gestures, toolbar rendering, real handwriting quality and the confidence threshold, ORT on a phone (speed, memory, the Android ORT artifact), the release (R8) build with ORT, the model download/install flow. Anything here is "unverified" until run on a device.
