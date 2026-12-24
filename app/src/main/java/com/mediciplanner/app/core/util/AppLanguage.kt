package com.mediciplanner.app.core.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * App display language. Bengali is the default; English is opt-in from Settings or Android 13+
 * per-app language settings.
 *
 * On API 33+, a non-empty [LocaleManager.getApplicationLocales] is treated as the source of truth
 * (empty falls back to SharedPreferences, defaulting to Bengali). On API 24–32, SharedPreferences
 * stores the choice synchronously for Application/Activity startup.
 */
object AppLanguage {
    const val BENGALI = "bn"
    const val ENGLISH = "en"

    private const val PREFS_NAME = "medici_language_prefs"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_LOCALE_MANAGER_MIGRATED = "locale_manager_migrated"

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Reads the Android 13+ per-app locale if explicitly set.
     * Maps first tag `"en"` -> [ENGLISH], any other non-empty tag -> [BENGALI], and empty -> `null`.
     */
    fun readSystemAppLocale(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val localeManager = context.applicationContext
            .getSystemService(LocaleManager::class.java) ?: return null
        val appLocales = localeManager.applicationLocales
        if (appLocales.isEmpty) return null
        val first = appLocales.get(0) ?: return null
        return if (first.language.equals(ENGLISH, ignoreCase = true)) ENGLISH else BENGALI
    }

    /**
     * One-time upgrade helper on API 33+: migrates a previously saved in-app English preference
     * into [LocaleManager] only when system per-app locales are still empty, without overwriting
     * any later OS-level changes.
     */
    fun migrateIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val preferences = prefs(context)
        if (preferences.getBoolean(KEY_LOCALE_MANAGER_MIGRATED, false)) return
        val localeManager = context.applicationContext
            .getSystemService(LocaleManager::class.java) ?: return
        val stored = preferences.getString(KEY_LANGUAGE, null)
        if (localeManager.applicationLocales.isEmpty && stored == ENGLISH) {
            localeManager.applicationLocales = LocaleList.forLanguageTags(ENGLISH)
        }
        preferences.edit().putBoolean(KEY_LOCALE_MANAGER_MIGRATED, true).apply()
    }

    fun current(context: Context): String {
        val systemLocale = readSystemAppLocale(context)
        if (systemLocale != null) return systemLocale
        val stored = prefs(context).getString(KEY_LANGUAGE, BENGALI)
        return if (stored == ENGLISH) ENGLISH else BENGALI
    }

    /**
     * Saves the selected language to SharedPreferences and, on API 33+, updates [LocaleManager]
     * only when the system per-app locale tag actually differs.
     *
     * @return `true` if [LocaleManager.setApplicationLocales] was invoked (meaning Android 13+
     * will handle Activity recreation automatically), `false` otherwise.
     */
    fun set(context: Context, language: String): Boolean {
        val value = if (language == ENGLISH) ENGLISH else BENGALI
        prefs(context)
            .edit()
            .putString(KEY_LANGUAGE, value)
            .apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.applicationContext
                .getSystemService(LocaleManager::class.java)
            if (localeManager != null && readSystemAppLocale(context) != value) {
                localeManager.applicationLocales = LocaleList.forLanguageTags(value)
                return true
            }
        }
        return false
    }

    // The language last applied to this process. Deliberately NOT derived from the JVM default locale,
    // so plain unit tests (which run with the machine's locale) keep the Bengali defaults.
    @Volatile
    private var active: String = BENGALI

    /** True when the app is currently displayed in English (used by locale-aware formatting helpers). */
    fun isEnglish(): Boolean = active == ENGLISH

    /** Returns a Context wrapped with a configuration matching [current] for receivers/channels. */
    fun localizedContext(context: Context): Context {
        val locale = Locale.forLanguageTag(current(context))
        val config = Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }
        return context.createConfigurationContext(config)
    }

    /**
     * Applies the current language to the process default locale and to [context]'s resources.
     *
     * @return the applied language code ([BENGALI] or [ENGLISH]).
     */
    fun apply(context: Context): String {
        val language = current(context)
        active = language
        val locale = Locale.forLanguageTag(language)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
        return language
    }
}
