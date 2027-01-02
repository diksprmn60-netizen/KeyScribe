package com.example.scanner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.formatFileSize
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily

/**
 * Full offline export sheet:
 * - Smart filename suggestion chips (detected date / invoice / title)
 * - Category tags
 * - Format selector (Searchable PDF, DOCX, TXT, JPG)
 * - Compression preset with live estimated output size
 * - Optional AES-128 PDF password protection & optional AES-256-GCM on-device encrypted copy
 * - One-tap Save As (SAF picker for Drive/OneDrive/Dropbox/folder) & System Share sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDocumentSheet(
    pages: List<ScannedPage>,
    smartSuggestion: SmartNameSuggestion,
    defaultEncryptLocally: Boolean,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onExportAndSaveAs: (ExportRequest) -> Unit,
    onExportAndShare: (ExportRequest) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var fileName by remember(smartSuggestion) { mutableStateOf(smartSuggestion.suggestedBaseName) }
    var selectedTag by remember(smartSuggestion) { mutableStateOf(smartSuggestion.suggestedCategory) }
    var selectedFormat by remember { mutableStateOf(ScanExportFormat.PDF) }
    var selectedCompression by remember { mutableStateOf(ExportCompression.BALANCED) }
    var lockWithPassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var saveEncryptedLocally by remember { mutableStateOf(defaultEncryptLocally) }
    val hasAnyStructuredLayout = remember(pages) {
        pages.any { it.layoutAnalysis?.hasStructuredData == true }
    }
    var includeStructuredSummary by remember(hasAnyStructuredLayout) {
        mutableStateOf(hasAnyStructuredLayout)
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val estBytes = remember(pages.size, selectedFormat, selectedCompression) {
        DocumentExportEngine.estimateSizeBytes(pages.size, selectedFormat, selectedCompression)
    }

    fun buildValidatedRequest(): ExportRequest? {
        validationError = null
        val clean = SmartNamingHelper.sanitizeFileBase(fileName)
        if (clean.isBlank()) {
            validationError = "Enter a valid filename."
            return null
        }
        val pw = if (selectedFormat == ScanExportFormat.PDF && lockWithPassword) {
            if (password.length < 4) {
                validationError = "Password must be at least 4 characters."
                return null
            }
            if (password != confirmPassword) {
                validationError = "Passwords do not match."
                return null
            }
            password
        } else {
            null
        }
        return ExportRequest(
            fileBaseName = clean,
            categoryTag = selectedTag,
            format = selectedFormat,
            compression = selectedCompression,
            password = pw,
            saveEncryptedLocally = saveEncryptedLocally,
            includeStructuredSummary = includeStructuredSummary,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export Scan (${pages.size}p)",
                        fontFamily = DisplayFontFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Filled.OfflineBolt, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(13.dp))
                        Text(
                            text = "Offline · No watermarks · Est. ~${formatFileSize(estBytes)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.tertiary,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close export sheet")
                }
            }

            // Filename + Smart suggestions
            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("Filename") },
                singleLine = true,
                suffix = { Text(".${selectedFormat.extension}", fontFamily = MonoFontFamily, fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth().testTag("export_filename_input"),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                smartSuggestion.candidateNames.forEach { suggestion ->
                    val active = fileName == suggestion
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) colors.primaryContainer else colors.surfaceContainerLow)
                            .border(1.dp, if (active) colors.primary else colors.outlineVariant, RoundedCornerShape(10.dp))
                            .clickable { fileName = suggestion }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = suggestion,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        )
                    }
                }
            }

            // Category Tags
            Text("Category Tag", style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ScanCategoryTag.entries.forEach { tag ->
                    val active = selectedTag == tag
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) colors.secondaryContainer else colors.surfaceContainerLow)
                            .border(1.dp, if (active) colors.secondary else colors.outlineVariant, RoundedCornerShape(10.dp))
                            .clickable { selectedTag = tag }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tag.label,
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
                        )
                    }
                }
            }

            // Export Format Grid (2x2)
            Text("Format", style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
            val rows = ScanExportFormat.entries.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { fmt ->
                            val active = selectedFormat == fmt
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) colors.primaryContainer else colors.surfaceContainerLow)
                                    .border(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) colors.primary else colors.outlineVariant,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable { selectedFormat = fmt }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("export_format_${fmt.name.lowercase()}"),
                            ) {
                                Text(
                                    text = fmt.label,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) colors.onPrimaryContainer else colors.onSurface,
                                )
                                Text(
                                    text = fmt.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 10.sp,
                                    color = if (active) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Compression Preset (relevant for PDF & JPG)
            AnimatedVisibility(visible = selectedFormat == ScanExportFormat.PDF || selectedFormat == ScanExportFormat.JPG) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Compression & File Size", style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExportCompression.entries.forEach { comp ->
                            val active = selectedCompression == comp
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) colors.primaryContainer else colors.surfaceContainerLow)
                                    .border(1.dp, if (active) colors.primary else colors.outlineVariant, RoundedCornerShape(10.dp))
                                    .clickable { selectedCompression = comp }
                                    .padding(vertical = 8.dp, horizontal = 6.dp)
                                    .testTag("export_comp_${comp.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = comp.label,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) colors.onPrimaryContainer else colors.onSurface,
                                )
                                Text(
                                    text = "~${comp.kbPerPageEstimate} KB/p",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.sp,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Security Options
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("Security & Local Vault", fontFamily = DisplayFontFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                if (selectedFormat == ScanExportFormat.PDF) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lock PDF with password", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("AES-128 encrypted · Required to open PDF", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Switch(
                            checked = lockWithPassword,
                            onCheckedChange = { lockWithPassword = it },
                            modifier = Modifier.testTag("export_pdf_password_toggle"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Append tables & charts summary page", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Adds vector tables & chart bars alongside the searchable OCR layer", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Switch(
                            checked = includeStructuredSummary,
                            onCheckedChange = { includeStructuredSummary = it },
                            modifier = Modifier.testTag("export_pdf_structured_summary_toggle"),
                        )
                    }
                    AnimatedVisibility(visible = lockWithPassword) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("PDF Password") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showPassword) "Hide password" else "Show password",
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("export_pdf_password_input"),
                            )
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text("Confirm Password") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth().testTag("export_pdf_password_confirm"),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Store encrypted on-device", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Also saves an AES-256-GCM copy in KeyScribe Vault", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Switch(
                        checked = saveEncryptedLocally,
                        onCheckedChange = { saveEncryptedLocally = it },
                        modifier = Modifier.testTag("export_vault_encrypt_toggle"),
                    )
                }
            }

            AnimatedVisibility(visible = validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { buildValidatedRequest()?.let(onExportAndShare) },
                    enabled = !isExporting,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("export_share_btn"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share / Cloud", fontSize = 12.sp)
                }
                Button(
                    onClick = { buildValidatedRequest()?.let(onExportAndSaveAs) },
                    enabled = !isExporting,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("export_save_as_btn"),
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onPrimary)
                    } else {
                        Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isExporting) "Exporting…" else "Save As", fontSize = 12.sp)
                }
            }
            Text(
                text = "Share / Cloud opens Android's share sheet for Google Drive, OneDrive, Dropbox, or email.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
