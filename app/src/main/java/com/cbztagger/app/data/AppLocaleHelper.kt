package com.cbztagger.app.data

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object AppLanguage {
    const val SYSTEM = "system"
    const val KOREAN = "ko"
    const val ENGLISH = "en"

    fun normalize(raw: String?): String = when (raw?.lowercase(Locale.US)) {
        KOREAN -> KOREAN
        ENGLISH -> ENGLISH
        else -> SYSTEM
    }
}

object AppLocaleHelper {
    // Captured before any in-app Locale.setDefault() overrides (fallback for API 26-32)
    private val initialSystemLocales: LocaleList = Resources.getSystem().configuration.locales

    private fun resolveSystemLocales(context: Context): LocaleList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val sysLocales = localeManager?.systemLocales
            if (sysLocales != null && !sysLocales.isEmpty) {
                return sysLocales
            }
        }
        return if (!initialSystemLocales.isEmpty) {
            initialSystemLocales
        } else {
            Resources.getSystem().configuration.locales
        }
    }

    fun resolveEffectiveLanguage(context: Context, savedLanguage: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val appLocales = localeManager?.applicationLocales
            if (appLocales != null) {
                if (appLocales.isEmpty) return AppLanguage.SYSTEM
                val first = appLocales[0]
                return when (first?.language?.lowercase(Locale.US)) {
                    AppLanguage.KOREAN -> AppLanguage.KOREAN
                    AppLanguage.ENGLISH -> AppLanguage.ENGLISH
                    else -> AppLanguage.normalize(savedLanguage)
                }
            }
        }
        return AppLanguage.normalize(savedLanguage)
    }

    /**
     * Updates in-process default [Locale] immediately without triggering an Android 13+
     * [LocaleManager] foreground window redraw. Call [syncSystemLocaleManager] in `onStop()`
     * to persist the selection to Android's per-app language settings silently off-screen.
     */
    fun applyLanguage(appContext: Context, languageCode: String) {
        val normalized = AppLanguage.normalize(languageCode)
        val locale = when (normalized) {
            AppLanguage.KOREAN -> Locale.forLanguageTag("ko")
            AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
            else -> resolveSystemLocales(appContext).let { list ->
                if (list.isEmpty) Locale.getDefault() else list[0]
            }
        }
        Locale.setDefault(locale)
    }

    fun syncSystemLocaleManager(appContext: Context, languageCode: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val normalized = AppLanguage.normalize(languageCode)
        val localeManager = appContext.getSystemService(LocaleManager::class.java) ?: return
        val targetList = when (normalized) {
            AppLanguage.KOREAN -> LocaleList.forLanguageTags("ko")
            AppLanguage.ENGLISH -> LocaleList.forLanguageTags("en")
            else -> LocaleList.getEmptyLocaleList()
        }
        if (localeManager.applicationLocales != targetList) {
            localeManager.applicationLocales = targetList
        }
    }

    fun createLocalizedContext(
        base: Context,
        baseConfig: Configuration = base.resources.configuration,
        languageCode: String,
    ): Context {
        val normalized = AppLanguage.normalize(languageCode)
        val targetLocales = when (normalized) {
            AppLanguage.KOREAN -> LocaleList.forLanguageTags("ko")
            AppLanguage.ENGLISH -> LocaleList.forLanguageTags("en")
            else -> resolveSystemLocales(base)
        }
        val config = Configuration(baseConfig)
        config.setLocales(targetLocales)
        if (!targetLocales.isEmpty) {
            config.setLayoutDirection(targetLocales[0])
        }
        val configContext = base.createConfigurationContext(config)
        return LocalizedContextWrapper(base, configContext)
    }

    fun wrapContext(base: Context): Context {
        val prefs = base.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        val lang = AppLanguage.normalize(prefs.getString(AppPreferences.KEY_APP_LANGUAGE, AppLanguage.SYSTEM))
        return createLocalizedContext(base, base.resources.configuration, lang)
    }

    private class LocalizedContextWrapper(
        base: Context,
        private val configContext: Context,
    ) : ContextWrapper(base) {
        override fun getResources(): Resources = configContext.resources
        override fun getAssets(): AssetManager = configContext.assets
    }
}
