package com.xnotes.ailasso

/** Minimal key/value storage, so the settings logic runs on the JVM; [SharedPrefsStore] is the Android one. */
interface KeyValueStore {
    fun getString(key: String): String?

    fun putString(key: String, value: String)
}

/** The tool's persisted settings: the mode, and (debug builds) whether the fake recogniser stands in for the model. */
class AiLassoSettings(private val store: KeyValueStore) {
    var mode: AiMode
        get() = AiMode.fromId(store.getString(KEY_MODE))
        set(value) = store.putString(KEY_MODE, value.id)

    var useFake: Boolean
        get() = store.getString(KEY_FAKE) == "1"
        set(value) = store.putString(KEY_FAKE, if (value) "1" else "0")

    private companion object {
        const val KEY_MODE = "mode"
        const val KEY_FAKE = "use_fake_recognizer"
    }
}
