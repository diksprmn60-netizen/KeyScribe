package com.example.data

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Immutable dictionary loaded from a separate JSON asset pack (`assets/i18n/<code>.json`).
 * Decoupled from keyboard typing/prediction languages so app UI localization can be updated
 * or reloaded cleanly without altering typing language profiles.
 */
class AppStrings(
    val language: AppLanguage,
    private val entries: Map<String, String>,
    private val fallbackEntries: Map<String, String> = emptyMap(),
) {
    val keyCount: Int
        get() = entries.size

    fun get(key: String, fallback: String = key): String =
        entries[key]?.takeIf { it.isNotEmpty() }
            ?: fallbackEntries[key]?.takeIf { it.isNotEmpty() }
            ?: fallback

    fun format(key: String, fallback: String, vararg args: Any): String {
        val pattern = get(key, fallback)
        return runCatching { String.format(language.javaLocale, pattern, *args) }
            .getOrElse { pattern }
    }

    fun keys(): Set<String> = entries.keys

    companion object {
        val EMPTY = AppStrings(AppLanguage.ENGLISH, emptyMap(), emptyMap())
    }
}

object AppStringCatalog {
    private const val ASSET_DIR = "i18n"
    private val cache = ConcurrentHashMap<String, Map<String, String>>()

    fun load(context: Context, language: AppLanguage): AppStrings {
        val englishMap = loadMap(context, AppLanguage.ENGLISH.code)
        val targetMap = if (language == AppLanguage.ENGLISH) {
            englishMap
        } else {
            loadMap(context, language.code)
        }
        return AppStrings(
            language = language,
            entries = targetMap.ifEmpty { englishMap },
            fallbackEntries = englishMap,
        )
    }

    fun clearCache() {
        cache.clear()
    }

    internal fun parseJsonMap(rawJson: String): Map<String, String> {
        if (rawJson.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(rawJson)
            buildMap {
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val key = iter.next()
                    val value = obj.optString(key, "")
                    if (value.isNotEmpty()) put(key, value)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun loadMap(context: Context, code: String): Map<String, String> {
        cache[code]?.let { if (it.isNotEmpty()) return it }
        val parsed = runCatching {
            context.assets.open("$ASSET_DIR/$code.json").bufferedReader(Charsets.UTF_8).use {
                parseJsonMap(it.readText())
            }
        }.getOrDefault(emptyMap())
        if (parsed.isNotEmpty()) {
            cache[code] = parsed
        }
        return parsed
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings.EMPTY }

@Composable
fun rememberAppStrings(language: AppLanguage): AppStrings {
    val context = LocalContext.current
    return remember(context, language) {
        AppStringCatalog.load(context, language)
    }
}

@Composable
fun appStr(key: String, fallback: String): String =
    LocalAppStrings.current.get(key, fallback)

@Composable
fun appStrFormat(key: String, fallback: String, vararg args: Any): String =
    LocalAppStrings.current.format(key, fallback, *args)

/**
 * Provides both the localized Android Resources context AND the separate JSON UI string pack
 * so every screen (MainActivity, SmartScannerActivity, KeyScribeImeService) reloads live.
 */
@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    syncSystemLocale: Boolean = false,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val localizedContext = rememberLocalizedContext(language)
    val appStrings = remember(baseContext, language) {
        AppStringCatalog.load(baseContext, language)
    }
    if (syncSystemLocale) {
        LaunchedEffect(language) {
            applySystemAppLocale(baseContext, language)
        }
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalAppStrings provides appStrings,
    ) {
        content()
    }
}
