package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppLanguage
import com.example.data.KeyboardSettings
import com.example.data.LocalAppStrings
import com.example.data.SettingsRepository
import com.example.data.appStr
import com.example.data.appStrFormat
import com.example.data.languagePillBadge
import com.example.data.shortLanguageCode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

data class MultiLanguageOption(
    val tag: String,
    val label: String,
    val nativeLabel: String,
)

object SupportedMultiLanguages {
    val ALL: List<MultiLanguageOption> = listOf(
        MultiLanguageOption("en-US", "English", "EN"),
        MultiLanguageOption("id-ID", "Bahasa Indonesia", "ID"),
        MultiLanguageOption("es-ES", "Español", "ES"),
        MultiLanguageOption("fr-FR", "Français", "FR"),
        MultiLanguageOption("de-DE", "Deutsch", "DE"),
        MultiLanguageOption("ja-JP", "日本語", "JA"),
        MultiLanguageOption("ko-KR", "한국어", "KO"),
        MultiLanguageOption("zh-CN", "中文", "ZH"),
    )
}

/**
 * Compact App Language live switcher backed by separate JSON asset packs (en.json / id.json).
 */
@Composable
fun AppLanguageSelectorCard(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val appStrings = LocalAppStrings.current

    SectionCard(
        title = appStr("app_language_section_title", stringResource(R.string.app_language_section_title)),
        icon = Icons.Filled.Language,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = appStr("app_language_label", stringResource(R.string.app_language_label)),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("settings_app_lang_pack_badge"),
            ) {
                Text(
                    text = appStrFormat(
                        "app_language_pack_badge",
                        "JSON Pack · %1\$d keys",
                        appStrings.keyCount,
                    ),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onPrimaryContainer,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppLanguage.entries.forEach { lang ->
                val selected = settings.appLanguage == lang
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) colors.primary else colors.outlineVariant,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            scope.launch { settingsRepository.setAppLanguage(lang) }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("settings_app_lang_${lang.code}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${lang.shortBadge} · ${lang.code}.json",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                        )
                        Text(
                            text = lang.displayName,
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = appStr("app_language_hint", stringResource(R.string.app_language_hint)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

/**
 * Unified multi-language selector + autocorrect controls shared across prediction,
 * handwriting, speech dictation, and math solver (independent from app UI language dataset).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiLanguageAndAutocorrectSection(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppLanguageSelectorCard(
            settings = settings,
            settingsRepository = settingsRepository,
        )

        SectionCard(
            title = appStr("active_languages_label", stringResource(R.string.active_languages_label)),
            icon = Icons.Filled.Language,
        ) {
            Text(
                text = appStr("active_languages_hint", stringResource(R.string.active_languages_hint)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SupportedMultiLanguages.ALL.forEach { option ->
                    val active = settings.activeLanguages.any {
                        shortLanguageCode(it) == shortLanguageCode(option.tag)
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) colors.primary else colors.surfaceVariant)
                            .border(
                                1.dp,
                                if (active) colors.primary else colors.outlineVariant,
                                RoundedCornerShape(999.dp),
                            )
                            .clickable {
                                scope.launch {
                                    settingsRepository.toggleActiveLanguage(option.tag, !active)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("settings_active_lang_${shortLanguageCode(option.tag)}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${languagePillBadge(option.tag)} · ${option.label}",
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) colors.onPrimary else colors.onSurface,
                        )
                    }
                }
            }
            val activeSummary = settings.activeLanguages
                .map { languagePillBadge(it) }
                .distinct()
                .joinToString(" · ")
                .ifBlank { "EN" }
            Text(
                text = "Active profile: $activeSummary",
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.primary,
            )
        }

        SectionCard(
            title = appStr("autocorrect_section_title", "Smart Autocorrect"),
            icon = Icons.Filled.Spellcheck,
        ) {
            ToggleRow(
                title = appStr("autocorrect_highlight_title", stringResource(R.string.autocorrect_highlight_title)),
                subtitle = appStr("autocorrect_highlight_subtitle", stringResource(R.string.autocorrect_highlight_subtitle)),
                checked = settings.autocorrectEnabled,
                onCheckedChange = { scope.launch { settingsRepository.setAutocorrectEnabled(it) } },
            )
            ToggleRow(
                title = appStr("autocorrect_auto_apply_title", stringResource(R.string.autocorrect_auto_apply_title)),
                subtitle = appStr("autocorrect_auto_apply_subtitle", stringResource(R.string.autocorrect_auto_apply_subtitle)),
                checked = settings.autoApplyAutocorrectOnSpace,
                onCheckedChange = {
                    scope.launch { settingsRepository.setAutoApplyAutocorrectOnSpace(it) }
                },
            )
        }
    }
}
