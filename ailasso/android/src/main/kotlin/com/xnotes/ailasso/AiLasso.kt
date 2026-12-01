package com.xnotes.ailasso

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.xnotes.ailasso.core.InkStroke
import com.xnotes.ailasso.core.ModelStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Which dialog the host composable ([AiLassoDialogs]) shows. */
enum class AiDialog { NONE, MODEL_MISSING, RESULT }

/**
 * Public entry point of the AI-lasso feature (the only class the host app talks to). Holds the mode, whether the AI
 * tool is armed, the dialog state and the model setup; upstream code calls [onButton] (toolbar tap), [onLasso]
 * (strokes the lasso caught) and renders [AiLassoDialogs]. Everything here runs on the main thread; recognition
 * itself moves to a background dispatcher in [ResultPresenter].
 */
object AiLasso {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var parts: Parts? = null
    private var job: Job? = null

    private class Parts(
        val settings: AiLassoSettings,
        val store: ModelStore,
        val host: RecognizerHost,
        val setup: ModelSetup,
        val presenter: ResultPresenter,
    )

    private val armedFlow = MutableStateFlow(false)
    private val modeFlow = MutableStateFlow(AiMode.DEFAULT)
    private val dialogFlow = MutableStateFlow(AiDialog.NONE)
    private val fakeFlow = MutableStateFlow(false)
    private val replaceErrorFlow = MutableStateFlow(false)
    private var target: ReplaceTarget? = null
    private var replacing = false
    private var appFilesDir: File? = null

    /** Whether the AI tool is the one armed (the host arms its lasso tool and sets this). Read on lasso end. */
    val armed: StateFlow<Boolean> = armedFlow
    val mode: StateFlow<AiMode> = modeFlow
    val dialog: StateFlow<AiDialog> = dialogFlow

    /** Debug builds only: the fake recogniser stands in for the model so the UI can be demoed without it. */
    val useFake: StateFlow<Boolean> = fakeFlow
    val isDebug: Boolean get() = BuildConfig.DEBUG

    /** True when the "Get AI model directly" button is offered (debug builds only). */
    val canDownload: Boolean get() = BuildConfig.DEBUG

    val isArmed: Boolean get() = armedFlow.value

    /** True while the result sheet's Replace button has a host to talk to. */
    internal val canReplace: Boolean get() = target != null

    /** True after a Replace that could not draw the formula, so the sheet can say so. */
    internal val replaceError: StateFlow<Boolean> = replaceErrorFlow

    /** Scratch directory for rendered formula pictures: cache, wiped once per process by the host's renderer. */
    val formulaDir: File get() = File(checkNotNull(appFilesDir) { "AiLasso.init(context) was not called" }, "formulas")

    /** Idempotent; called from the toolbar item before anything else. */
    fun init(context: Context) {
        if (parts != null) return
        val app = context.applicationContext
        appFilesDir = File(app.cacheDir, "ailasso")
        val settings = AiLassoSettings(SharedPrefsStore(app))
        val store = ModelStore(File(app.filesDir, "ailasso"))
        val host = RecognizerHost(store, settings)
        val setup = ModelSetup(store, File(app.cacheDir, "ailasso"), com.xnotes.ailasso.core.ModelBundle.ZIP_BYTES)
        parts = Parts(settings, store, host, setup, ResultPresenter({ host.get() }))
        modeFlow.value = settings.mode
        fakeFlow.value = BuildConfig.DEBUG && settings.useFake
    }

    internal val setupState: StateFlow<SetupState> get() = requireParts().setup.state
    internal val resultState: StateFlow<ResultState> get() = requireParts().presenter.state

    fun setArmed(armed: Boolean) {
        armedFlow.value = armed
    }

    fun selectMode(mode: AiMode) {
        if (!mode.implemented) return
        requireParts().settings.mode = mode
        modeFlow.value = mode
    }

    fun setUseFake(on: Boolean) {
        if (!BuildConfig.DEBUG) return
        requireParts().settings.useFake = on
        fakeFlow.value = on
    }

    /** The toolbar button was tapped: with no model (and no debug fake) the model-missing dialog opens. */
    fun onButton() {
        if (!requireParts().host.isReady()) {
            requireParts().setup.reset()
            dialogFlow.value = AiDialog.MODEL_MISSING
        }
    }

    /**
     * The lasso caught [strokes] (drawing order, page coordinates): recognise them and show the result sheet.
     * With a [replaceTarget] the sheet also offers "Replace" (ink hidden behind the formula); without one it does not.
     */
    fun onLasso(strokes: List<InkStroke>, replaceTarget: ReplaceTarget? = null) {
        val p = requireParts()
        target = replaceTarget
        replaceErrorFlow.value = false
        if (!p.host.isReady()) {
            p.setup.reset()
            dialogFlow.value = AiDialog.MODEL_MISSING
            return
        }
        dialogFlow.value = AiDialog.RESULT
        job?.cancel()
        job = scope.launch { p.presenter.recognize(strokes) }
    }

    /** Replace tapped on a finished result: the host swaps ink for formula, then the sheet closes. */
    internal fun replaceWithResult() {
        val done = resultState.value as? ResultState.Done ?: return
        val t = target ?: return
        if (replacing) return
        replacing = true
        replaceErrorFlow.value = false
        scope.launch {
            try {
                if (t.replace(done.latex, done.confidence, done.alternatives)) dismissDialog() else replaceErrorFlow.value = true
            } finally {
                replacing = false
            }
        }
    }

    fun dismissDialog() {
        target = null
        job?.cancel()
        requireParts().presenter.dismiss()
        dialogFlow.value = AiDialog.NONE
    }

    /** Verified install of a zip the user picked (SAF stream). */
    fun importModel(open: () -> InputStream) {
        installModel(downloading = false, open)
    }

    /** Debug builds only: downloads the release asset. The release manifest has no INTERNET permission. */
    fun downloadModel() {
        if (!BuildConfig.DEBUG) return
        installModel(downloading = true) {
            val c = URL(com.xnotes.ailasso.core.ModelBundle.DOWNLOAD_URL).openConnection() as HttpURLConnection
            c.connectTimeout = TIMEOUT_MS
            c.readTimeout = TIMEOUT_MS
            c.inputStream
        }
    }

    private fun installModel(downloading: Boolean, open: () -> InputStream) {
        val p = requireParts()
        job?.cancel()
        job =
            scope.launch {
                p.host.release()
                p.setup.install(downloading, open)
                if (p.setup.state.value == SetupState.Done) dialogFlow.value = AiDialog.NONE
            }
    }

    private fun requireParts() = checkNotNull(parts) { "AiLasso.init(context) was not called" }

    /** The lasso-with-AI glyph for the toolbar (tinted by the host like every other icon). */
    @Composable
    fun icon(): ImageVector = ImageVector.vectorResource(R.drawable.ic_ai_lasso)

    private const val TIMEOUT_MS = 30_000
}
