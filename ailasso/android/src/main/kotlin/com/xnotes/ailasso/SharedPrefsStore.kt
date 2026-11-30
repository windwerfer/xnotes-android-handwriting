package com.xnotes.ailasso

import android.content.Context

/** [KeyValueStore] over the feature's own SharedPreferences file, so no upstream settings file is touched. */
class SharedPrefsStore(context: Context) : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences("ailasso", Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()
}
