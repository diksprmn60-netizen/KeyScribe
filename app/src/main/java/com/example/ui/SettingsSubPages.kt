package com.example.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily

/**
 * Drill-down sub-setting destinations so long or dense Settings decks stay clean and scannable.
 */
enum class SettingsSubPage(
    val parentDeck: SettingsDeck,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val icon: ImageVector,
) {
    STYLE_LAYOUT_STUDIO(
        parentDeck = SettingsDeck.STYLE,
        titleRes = R.string.sub_style_studio_title,
        descRes = R.string.sub_style_studio_desc,
        icon = Icons.Filled.DashboardCustomize,
    ),
    STYLE_TOOLBAR_STRIP(
        parentDeck = SettingsDeck.STYLE,
        titleRes = R.string.sub_style_toolbar_title,
        descRes = R.string.sub_style_toolbar_desc,
        icon = Icons.Filled.ViewAgenda,
    ),
    STYLE_KEYS_SPACING(
        parentDeck = SettingsDeck.STYLE,
        titleRes = R.string.sub_style_keys_title,
        descRes = R.string.sub_style_keys_desc,
        icon = Icons.Filled.Tune,
    ),
    THEME_POSITION(
        parentDeck = SettingsDeck.THEME,
        titleRes = R.string.sub_theme_position_title,
        descRes = R.string.sub_theme_position_desc,
        icon = Icons.Filled.AspectRatio,
    ),
    TYPING_LANGUAGES_AUTOCORRECT(
        parentDeck = SettingsDeck.TYPING,
        titleRes = R.string.sub_typing_lang_title,
        descRes = R.string.sub_typing_lang_desc,
        icon = Icons.Filled.Language,
    ),
    TYPING_SHORTCUTS(
        parentDeck = SettingsDeck.TYPING,
        titleRes = R.string.sub_typing_shortcuts_title,
        descRes = R.string.sub_typing_shortcuts_desc,
        icon = Icons.Filled.AutoFixHigh,
    ),
    TYPING_AI_KEYS(
        parentDeck = SettingsDeck.TYPING,
        titleRes = R.string.sub_typing_ai_title,
        descRes = R.string.sub_typing_ai_desc,
        icon = Icons.Filled.Key,
    ),
    TYPING_TRACKPAD_OCR(
        parentDeck = SettingsDeck.TYPING,
        titleRes = R.string.sub_typing_trackpad_ocr_title,
        descRes = R.string.sub_typing_trackpad_ocr_desc,
        icon = Icons.Filled.TouchApp,
    ),
    TYPING_GESTURES(
        parentDeck = SettingsDeck.TYPING,
        titleRes = R.string.sub_typing_gestures_title,
        descRes = R.string.sub_typing_gestures_desc,
        icon = Icons.Filled.Gesture,
    ),
    TYPING_USER_DICTIONARY(
        parentDeck = SettingsDeck.TYPING,
        titleRes = R.string.sub_typing_user_dict_title,
        descRes = R.string.sub_typing_user_dict_desc,
        icon = Icons.Filled.Book,
    ),
    HAPTICS_PER_KEY(
        parentDeck = SettingsDeck.HAPTICS,
        titleRes = R.string.sub_haptics_per_key_title,
        descRes = R.string.sub_haptics_per_key_desc,
        icon = Icons.Filled.Vibration,
    ),
    TOOLBAR_FEATURES_ORDER(
        parentDeck = SettingsDeck.TOOLBAR,
        titleRes = R.string.sub_toolbar_order_title,
        descRes = R.string.sub_toolbar_order_desc,
        icon = Icons.AutoMirrored.Filled.ViewQuilt,
    ),
    TOOLBAR_EXPRESSION_PACKS(
        parentDeck = SettingsDeck.TOOLBAR,
        titleRes = R.string.sub_toolbar_packs_title,
        descRes = R.string.sub_toolbar_packs_desc,
        icon = Icons.Filled.SentimentSatisfiedAlt,
    ),
    TOOLBAR_UTILITY_CLIPBOARD(
        parentDeck = SettingsDeck.TOOLBAR,
        titleRes = R.string.sub_toolbar_utility_title,
        descRes = R.string.sub_toolbar_utility_desc,
        icon = Icons.Filled.Tune,
    ),
    VOICE_TINYASR_PACKS(
        parentDeck = SettingsDeck.VOICE,
        titleRes = R.string.sub_voice_tinyasr_title,
        descRes = R.string.sub_voice_tinyasr_desc,
        icon = Icons.Filled.GraphicEq,
    ),
    VOICE_LANGUAGES(
        parentDeck = SettingsDeck.VOICE,
        titleRes = R.string.sub_voice_languages_title,
        descRes = R.string.sub_voice_languages_desc,
        icon = Icons.Filled.Language,
    ),
    VOICE_NOTCH_OVERLAY(
        parentDeck = SettingsDeck.VOICE,
        titleRes = R.string.sub_voice_notch_title,
        descRes = R.string.sub_voice_notch_desc,
        icon = Icons.Filled.Layers,
    ),
    VOICE_HARDWARE_SHORTCUTS(
        parentDeck = SettingsDeck.VOICE,
        titleRes = R.string.sub_voice_hardware_title,
        descRes = R.string.sub_voice_hardware_desc,
        icon = Icons.Filled.Keyboard,
    ),
    STORAGE_VAULT_EXPORT(
        parentDeck = SettingsDeck.STORAGE,
        titleRes = R.string.sub_storage_vault_title,
        descRes = R.string.sub_storage_vault_desc,
        icon = Icons.Filled.Storage,
    ),
    STORAGE_UPDATES_MODELS(
        parentDeck = SettingsDeck.STORAGE,
        titleRes = R.string.sub_storage_updates_title,
        descRes = R.string.sub_storage_updates_desc,
        icon = Icons.Filled.SystemUpdate,
    ),
}

@Composable
internal fun SubSettingNavRow(
    subPage: SettingsSubPage,
    summaryBadge: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.background)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("settings_sub_${subPage.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = subPage.icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(subPage.titleRes),
                fontFamily = DisplayFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(subPage.descRes),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summaryBadge.isNullOrBlank()) {
                Text(
                    text = summaryBadge,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(subPage.titleRes),
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
