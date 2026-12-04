package com.queststore.data

import android.content.Context
import com.queststore.BuildConfig

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var catalogUrl: String
        get() = prefs.getString(KEY_URL, null) ?: BuildConfig.DEFAULT_CATALOG_URL
        set(value) = prefs.edit().putString(KEY_URL, value).apply()

    /** Необязательный токен: отправляется как "Authorization: Bearer <token>". */
    var authToken: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    /** Удалять скачанные файлы после успешной установки. */
    var deleteAfterInstall: Boolean
        get() = prefs.getBoolean(KEY_DELETE, true)
        set(value) = prefs.edit().putBoolean(KEY_DELETE, value).apply()

    private companion object {
        const val KEY_URL = "catalog_url"
        const val KEY_TOKEN = "auth_token"
        const val KEY_DELETE = "delete_after_install"
    }
}
