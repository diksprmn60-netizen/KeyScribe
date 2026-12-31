package com.example.scanner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.HandwritingPackState
import com.example.ai.OcrScriptPack
import com.example.ai.OfflineOcrModelManager
import com.example.ai.OfflinePackStatus
import com.example.ai.ScriptPackState
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

/**
 * Unified sheet for checking, downloading, selecting, and managing offline AI OCR
 * script packs and offline handwriting recognition models.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineOcrModelsSheet(
    selectedScript: OcrScriptPack,
    onSelectScript: (OcrScriptPack) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val scriptStates by OfflineOcrModelManager.scriptStates.collectAsState()
    val handwritingStates by OfflineOcrModelManager.handwritingStates.collectAsState()
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isRefreshing = true
        OfflineOcrModelManager.refreshAllStatuses(context)
        isRefreshing = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.OfflineBolt,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline AI OCR Models",
                        fontFamily = DisplayFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "Runs 100% locally after download · Zero document uploads",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            isRefreshing = true
                            OfflineOcrModelManager.refreshAllStatuses(context)
                            isRefreshing = false
                        }
                    },
                    modifier = Modifier.testTag("offline_models_refresh_btn"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh model statuses")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            if (isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "script_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Icon(Icons.Filled.Translate, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "PRINTED OCR SCRIPT PACKS",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                        )
                    }
                }

                items(scriptStates, key = { "script_${it.pack.name}" }) { item ->
                    ScriptModelCard(
                        item = item,
                        isSelected = item.pack == selectedScript,
                        onSelect = { onSelectScript(item.pack) },
                        onDownload = {
                            scope.launch {
                                OfflineOcrModelManager.downloadScriptPack(context, item.pack)
                            }
                        },
                    )
                }

                item(key = "hw_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Icon(Icons.Filled.Draw, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "OFFLINE HANDWRITING AI PACKS",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.tertiary,
                        )
                    }
                }

                items(handwritingStates, key = { "hw_${it.descriptor.languageTag}" }) { item ->
                    HandwritingModelCard(
                        item = item,
                        onDownload = {
                            scope.launch {
                                OfflineOcrModelManager.downloadHandwritingPack(item.descriptor.languageTag)
                            }
                        },
                        onRemove = {
                            scope.launch {
                                OfflineOcrModelManager.deleteHandwritingPack(item.descriptor.languageTag)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScriptModelCard(
    item: ScriptPackState,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isReady = item.status == OfflinePackStatus.BUILT_IN || item.status == OfflinePackStatus.READY_OFFLINE
    val isDownloading = item.status == OfflinePackStatus.DOWNLOADING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) colors.primaryContainer.copy(alpha = 0.45f) else colors.surfaceContainerLow)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) colors.primary else colors.outlineVariant,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(enabled = isReady, onClick = onSelect)
            .padding(12.dp)
            .testTag("ocr_script_card_${item.pack.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.pack.displayName,
                    fontFamily = DisplayFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = item.pack.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = when (item.status) {
                        OfflinePackStatus.BUILT_IN -> "Built In · Ready Offline"
                        OfflinePackStatus.READY_OFFLINE -> "Ready Offline · ${item.pack.approxSizeLabel}"
                        OfflinePackStatus.DOWNLOADING -> "Downloading ${(item.progressFraction * 100).toInt()}%…"
                        OfflinePackStatus.ERROR -> item.errorMessage ?: "Download failed"
                        OfflinePackStatus.NOT_DOWNLOADED -> "Not downloaded · ${item.pack.approxSizeLabel}"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = when (item.status) {
                        OfflinePackStatus.BUILT_IN, OfflinePackStatus.READY_OFFLINE -> colors.tertiary
                        OfflinePackStatus.ERROR -> colors.error
                        else -> colors.onSurfaceVariant
                    },
                )
            }

            if (isReady) {
                if (isSelected) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primary)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Active OCR pack",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Active",
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onPrimary,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onSelect,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Use", fontSize = 12.sp)
                    }
                }
            } else if (!isDownloading) {
                Button(
                    onClick = onDownload,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("download_script_${item.pack.name.lowercase()}"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (item.status == OfflinePackStatus.ERROR) "Retry" else "Download", fontSize = 12.sp)
                }
            }
        }

        if (isDownloading) {
            LinearProgressIndicator(
                progress = { item.progressFraction.coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun HandwritingModelCard(
    item: HandwritingPackState,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isReady = item.status == OfflinePackStatus.READY_OFFLINE
    val isDownloading = item.status == OfflinePackStatus.DOWNLOADING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.descriptor.label,
                    fontFamily = DisplayFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = when (item.status) {
                        OfflinePackStatus.READY_OFFLINE -> "Ready Offline · ${item.descriptor.approxSizeLabel}"
                        OfflinePackStatus.DOWNLOADING -> "Downloading model…"
                        OfflinePackStatus.ERROR -> item.errorMessage ?: "Download failed"
                        else -> "Downloadable · ${item.descriptor.approxSizeLabel}"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = when (item.status) {
                        OfflinePackStatus.READY_OFFLINE -> colors.tertiary
                        OfflinePackStatus.ERROR -> colors.error
                        else -> colors.onSurfaceVariant
                    },
                )
            }
            if (isReady) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.tertiaryContainer)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("Offline OK", fontFamily = MonoFontFamily, fontSize = 10.sp, color = colors.onTertiaryContainer)
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Remove ${item.descriptor.label}",
                        tint = colors.onSurfaceVariant,
                    )
                }
            } else if (!isDownloading) {
                OutlinedButton(
                    onClick = onDownload,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("download_hw_${item.descriptor.languageTag}"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (item.status == OfflinePackStatus.ERROR) "Retry" else "Get", fontSize = 12.sp)
                }
            }
        }
        if (isDownloading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp))
        }
    }
}
