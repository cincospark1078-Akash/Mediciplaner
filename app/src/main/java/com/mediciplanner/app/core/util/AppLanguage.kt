package com.mediciplanner.app.core.util

import android.content.Context
import java.util.Locale

/**
 * App display language. Bengali is the default; English is opt-in from Settings.
 *
 * The choice is kept in SharedPreferences (not DataStore) because it must be read synchronously in
 * Application/Activity startup, before any UI exists.
 */
object AppLanguage {
    const val BENGALI = "bn"
    const val ENGLISH = "en"

    private const val PREFS_NAME = "medici_language_prefs"
    private const val KEY_LANGUAGE = "app_language"

    fun current(context: Context): String {
        val stored = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, BENGALI)
        return if (stored == ENGLISH) ENGLISH else BENGALI
    }

    fun set(context: Context, language: String) {
        val value = if (language == ENGLISH) ENGLISH else BENGALI
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, value)
            .apply()
    }

    // The language last applied to this process. Deliberately NOT derived from the JVM default locale,
    // so plain unit tests (which run with the machine's locale) keep the Bengali defaults.
    @Volatile
    private var active: String = BENGALI

    /** True when the app is currently displayed in English (used by locale-aware formatting helpers). */
    fun isEnglish(): Boolean = active == ENGLISH

    /** Applies the saved language to the process default locale and to [context]'s resources. */
    fun apply(context: Context) {
        val language = current(context)
        active = language
        val locale = Locale(language)
        Locale.setDefault(locale)
        val config = context.resources.configuration
        config.setLocale(locale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }
}
