package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ai.TinyAsrPackCatalog
import com.example.ai.TinyAsrPackStatus
import com.example.ai.TinyAsrPackViewModel
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.data.languagePillBadge
import com.example.data.shortLanguageCode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

/**
 * Downloadable TinyASR Voice Pack Manager UI.
 * Supports custom HTTPS model-weight pack URLs, progress/cancel, SHA-256 verification,
 * storage footprint tracking, and clearly displays Android On-Device Speech fallback.
 */
@Composable
fun TinyAsrPacksSection(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val viewModel: TinyAsrPackViewModel = viewModel(
        factory = remember(context) { TinyAsrPackViewModel.Factory(context) }
    )
    val packItems by viewModel.items.collectAsStateWithLifecycle()
    val totalBytes by viewModel.totalStorageBytes.collectAsStateWithLifecycle()

    var customUrlDraft by remember(settings.tinyAsrCustomUrl) {
        mutableStateOf(settings.tinyAsrCustomUrl)
    }

    SectionCard(
        title = stringResource(R.string.tinyasr_section_title),
        icon = Icons.Filled.GraphicEq,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.primaryContainer.copy(alpha = 0.55f))
                .border(0.75.dp, colors.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Fallback Engine: Android On-Device Speech",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
                Text(
                    text = stringResource(R.string.tinyasr_policy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Local pack storage",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = TinyAsrPackCatalog.formatBytes(totalBytes),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }

        OutlinedTextField(
            value = customUrlDraft,
            onValueChange = { customUrlDraft = it },
            label = { Text("Custom HTTPS pack URL (weight/data file)") },
            placeholder = { Text("https://example.com/tinyasr-id-int8.bin") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tinyasr_custom_url_input"),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { scope.launch { settingsRepository.setTinyAsrCustomUrl(customUrlDraft) } },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("tinyasr_save_url_btn"),
            ) {
                Text("Save URL", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { viewModel.refresh() },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Refresh", fontSize = 12.sp)
            }
        }

        val urlValidation = remember(customUrlDraft) {
            if (customUrlDraft.isBlank()) null else TinyAsrPackCatalog.validatePackUrl(customUrlDraft)
        }
        if (urlValidation is TinyAsrPackCatalog.UrlValidation.Invalid) {
            Text(
                text = urlValidation.reason,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = colors.error,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            packItems.forEach { item ->
                val pack = item.pack
                val isLangActive = settings.activeLanguages.any {
                    shortLanguageCode(it) == shortLanguageCode(pack.languageTag)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isLangActive) colors.primaryContainer.copy(alpha = 0.28f) else colors.background)
                        .border(
                            0.75.dp,
                            if (isLangActive) colors.primary.copy(alpha = 0.55f) else colors.outlineVariant,
                            RoundedCornerShape(12.dp),
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isLangActive) colors.primary else colors.surfaceVariant)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = languagePillBadge(pack.languageTag),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isLangActive) colors.onPrimary else colors.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = pack.displayName,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "v${pack.version} · ~${pack.approxSizeMb} MB · ${pack.quantization}",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }

                    when (val status = item.status) {
                        is TinyAsrPackStatus.Downloading -> {
                            LinearProgressIndicator(
                                progress = { (status.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Downloading ${status.progressPercent}% (${TinyAsrPackCatalog.formatBytes(status.bytesRead)})",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = colors.primary,
                                )
                                OutlinedButton(
                                    onClick = { viewModel.cancel(pack.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Cancel", modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Cancel", fontSize = 11.sp)
                                }
                            }
                        }

                        is TinyAsrPackStatus.Installed -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Installed",
                                    tint = if (status.verifiedMatchesExpected) colors.tertiary else colors.error,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Installed (${TinyAsrPackCatalog.formatBytes(status.fileBytes)}) · SHA-256: ${status.sha256.take(10)}…",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = if (status.verifiedMatchesExpected) colors.tertiary else colors.error,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.verify(pack) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Verify SHA-256", fontSize = 11.sp)
                                }
                                IconButton(
                                    onClick = { viewModel.delete(pack) },
                                    modifier = Modifier.testTag("tinyasr_delete_${pack.id}"),
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete ${pack.displayName}",
                                        tint = colors.error,
                                    )
                                }
                            }
                        }

                        is TinyAsrPackStatus.Error -> {
                            Text(
                                text = status.message,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = colors.error,
                            )
                            Button(
                                onClick = {
                                    val urlToUse = customUrlDraft.trim().ifBlank { pack.defaultUrl }
                                    viewModel.download(pack, urlToUse)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tinyasr_retry_${pack.id}"),
                            ) {
                                Text("Retry", fontSize = 11.sp)
                            }
                        }

                        TinyAsrPackStatus.NotInstalled -> {
                            val targetUrl = customUrlDraft.trim().ifBlank { pack.defaultUrl }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (targetUrl.isBlank()) {
                                        "Set HTTPS pack URL above · Fallback active"
                                    } else {
                                        "Ready to download"
                                    },
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            if (customUrlDraft.isNotBlank()) {
                                                settingsRepository.setTinyAsrCustomUrl(customUrlDraft)
                                            }
                                        }
                                        viewModel.download(pack, targetUrl)
                                    },
                                    enabled = targetUrl.isNotBlank(),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tinyasr_download_${pack.id}"),
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Get", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
