package com.example.data

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Primary app UI language (English or Bahasa Indonesia).
 * Switching updates Compose resources live via [rememberLocalizedContext] and seeds
 * the active typing/handwriting/speech language profile without removing extra languages.
 */
enum class AppLanguage(
    val code: String,
    val displayName: String,
    val shortBadge: String,
    val defaultLocaleTag: String,
    val decimalCommaDefault: Boolean,
) {
    ENGLISH("en", "English", "EN", "en-US", decimalCommaDefault = false),
    INDONESIAN("id", "Bahasa Indonesia", "ID", "id-ID", decimalCommaDefault = true);

    val javaLocale: Locale
        get() = if (this == INDONESIAN) Locale.forLanguageTag("id-ID") else Locale.US

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: ENGLISH
    }
}

/**
 * Converts a full BCP-47 locale tag (e.g. "id-ID", "en-US") into the short code used by
 * ML Kit Digital Ink and compact keyboard pills.
 */
fun shortLanguageCode(tag: String): String =
    tag.substringBefore('-').substringBefore('_').lowercase().ifBlank { "en" }

fun languagePillBadge(tag: String): String = shortLanguageCode(tag).uppercase()

/**
 * Normalizes decimal commas (e.g., `3,5 + 2,25` → `3.5 + 2.25`) for locales like Indonesian,
 * while preserving commas inside function calls such as `gcd(12, 8)`.
 */
fun normalizeDecimalForMath(rawExpression: String, languageTag: String): String {
    val isCommaDecimalLocale = shortLanguageCode(languageTag) in setOf("id", "de", "fr", "es", "pt")
    if (!isCommaDecimalLocale || ',' !in rawExpression) return rawExpression
    // Avoid altering function-argument commas like gcd(12, 8) or int(x^2, 0, 1)
    if (Regex("[a-zA-Z]+\\s*\\([^)]*,[^)]*\\)").containsMatchIn(rawExpression)) {
        return rawExpression
    }
    return rawExpression.replace(Regex("(\\d),(\\d)"), "$1.$2")
}

/**
 * Updates Android's system per-app locale on API 33+ when invoked from the UI,
 * keeping system pickers and notifications aligned with the in-app choice.
 */
fun applySystemAppLocale(context: Context, language: AppLanguage) {
    val locale = language.javaLocale
    Locale.setDefault(locale)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
            val lm = context.getSystemService(LocaleManager::class.java)
            lm?.applicationLocales = LocaleList.forLanguageTags(language.defaultLocaleTag)
        }
    }
}

/**
 * Returns a Context whose Resources resolve strings for [language] immediately without
 * requiring an Activity recreate or AppCompat dependency.
 */
@Composable
fun rememberLocalizedContext(language: AppLanguage): Context {
    val baseContext = LocalContext.current
    return remember(baseContext, language) {
        baseContext.withAppLanguage(language)
    }
}

fun Context.withAppLanguage(language: AppLanguage): Context {
    val locale = language.javaLocale
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    config.setLocales(LocaleList(locale))
    val localized = createConfigurationContext(config)
    return LocalizedContextWrapper(localized, this)
}

/**
 * Keeps `stringResource(...)` backed by localized resources while preserving Activity lookup
 * for launchers and system services.
 */
private class LocalizedContextWrapper(
    private val localized: Context,
    base: Context,
) : ContextWrapper(base) {
    override fun getResources() = localized.resources
    override fun getAssets() = localized.assets
}
