package com.termux.app.settings.data

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import com.termux.R
import java.util.Locale

/**
 * Manages hybrid per-app language preferences (Android 13+ system LocaleManager and
 * Android 7-12 AppCompat storage) across System Default, Turkish, and English.
 */
object AppLanguageManager {

    const val TAG_SYSTEM = ""
    const val TAG_TURKISH = "tr"
    const val TAG_ENGLISH = "en"

    fun normalizeTag(tag: String?): String {
        val clean = tag?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            clean == TAG_TURKISH || clean.startsWith("tr-") || clean.startsWith("tr_") -> TAG_TURKISH
            clean == TAG_ENGLISH || clean.startsWith("en-") || clean.startsWith("en_") -> TAG_ENGLISH
            else -> TAG_SYSTEM
        }
    }

    fun getSelectedLanguageTag(context: Context): String {
        val delegateLocales = AppCompatDelegate.getApplicationLocales()
        if (!delegateLocales.isEmpty) {
            return normalizeTag(delegateLocales[0]?.language)
        }
        val locales = LocaleManagerCompat.getApplicationLocales(context)
        if (locales.isEmpty) {
            return TAG_SYSTEM
        }
        return normalizeTag(locales[0]?.language)
    }

    fun applyLanguageTag(tag: String) {
        val clean = normalizeTag(tag)
        val locales = if (clean.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(clean)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    @JvmStatic
    fun isTurkishLocale(context: Context?): Boolean = isTurkishLocale(context, null)

    @JvmStatic
    fun isTurkishLocale(context: Context?, explicitTag: String?): Boolean =
        resolveEffectiveLanguageTag(context, null, explicitTag).equals(TAG_TURKISH, ignoreCase = true)

    @JvmStatic
    fun resolveEffectiveLanguageTag(
        context: Context?,
        config: Configuration?,
        explicitTag: String? = null,
    ): String {
        if (explicitTag != null) {
            val normalized = normalizeTag(explicitTag)
            if (normalized.isNotEmpty()) {
                return normalized
            }
            return resolveSystemLanguageTag(context, config)
        }
        val delegateLocales = AppCompatDelegate.getApplicationLocales()
        if (!delegateLocales.isEmpty) {
            val lang = delegateLocales[0]?.language
            if (!lang.isNullOrBlank()) {
                return lang.lowercase(Locale.ROOT)
            }
        }
        if (context != null) {
            val appLocales = LocaleManagerCompat.getApplicationLocales(context)
            if (!appLocales.isEmpty) {
                val appLang = appLocales[0]?.language
                if (!appLang.isNullOrBlank()) {
                    return appLang.lowercase(Locale.ROOT)
                }
            }
        }
        return resolveSystemLanguageTag(context, config)
    }

    private fun resolveSystemLanguageTag(context: Context?, config: Configuration?): String {
        if (config != null) {
            val cfgLocales = ConfigurationCompat.getLocales(config)
            if (!cfgLocales.isEmpty) {
                val cfgLang = cfgLocales[0]?.language
                if (!cfgLang.isNullOrBlank()) {
                    return cfgLang.lowercase(Locale.ROOT)
                }
            }
        }
        val systemLocales = ConfigurationCompat.getLocales(Resources.getSystem().configuration)
        if (!systemLocales.isEmpty) {
            val sysLang = systemLocales[0]?.language
            if (!sysLang.isNullOrBlank()) {
                return sysLang.lowercase(Locale.ROOT)
            }
        }
        if (context != null) {
            val ctxLocales = ConfigurationCompat.getLocales(context.resources.configuration)
            if (!ctxLocales.isEmpty) {
                val ctxLang = ctxLocales[0]?.language
                if (!ctxLang.isNullOrBlank()) {
                    return ctxLang.lowercase(Locale.ROOT)
                }
            }
        }
        return Locale.getDefault().language.lowercase(Locale.ROOT)
    }

    @JvmStatic
    fun resolveContextForTag(context: Context, explicitTag: String?): Context {
        if (explicitTag == null) {
            return ContextCompat.getContextForLanguage(context)
        }
        val clean = normalizeTag(explicitTag)
        val targetLocale = if (clean.isEmpty()) {
            ConfigurationCompat.getLocales(Resources.getSystem().configuration)[0] ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(clean)
        }
        val config = Configuration(context.resources.configuration)
        config.setLocale(targetLocale)
        return context.createConfigurationContext(config)
    }

    fun buildLanguageOptions(context: Context): List<ChoiceOption> = listOf(
        ChoiceOption(TAG_SYSTEM, context.getString(R.string.app_language_system_default)),
        ChoiceOption(TAG_TURKISH, context.getString(R.string.app_language_turkish)),
        ChoiceOption(TAG_ENGLISH, context.getString(R.string.app_language_english)),
    )
}
