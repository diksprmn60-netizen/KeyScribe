package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.AppUpdateManager
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

private enum class GuideFilter(val label: String) {
    ALL("All"),
    SHOWCASE("Demos & SS"),
    FEATURES("Features"),
    HOW_TO("How to Use"),
    COMPANION("Lectio Suite"),
}

private data class GuideFeatureItem(
    val title: String,
    val summary: String,
    val icon: ImageVector,
)

/**
 * Illustrated in-app guide introducing KeyScribe features, animated GIF & screenshot showcases,
 * step-by-step usage, live APK update checks, and the companion Lectio ecosystem.
 */
@Composable
fun GuideScreen(
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var activeFilterName by rememberSaveable { mutableStateOf(GuideFilter.ALL.name) }
    val activeFilter = GuideFilter.entries.find { it.name == activeFilterName } ?: GuideFilter.ALL

    val showShowcase = activeFilter == GuideFilter.ALL || activeFilter == GuideFilter.SHOWCASE
    val showFeatures = activeFilter == GuideFilter.ALL || activeFilter == GuideFilter.FEATURES
    val showHowTo = activeFilter == GuideFilter.ALL || activeFilter == GuideFilter.HOW_TO
    val showCompanion = activeFilter == GuideFilter.ALL || activeFilter == GuideFilter.COMPANION
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var updateCheckMessage by remember { mutableStateOf<String?>(null) }

    val triggerManualUpdateCheck = {
        isCheckingUpdates = true
        updateCheckMessage = null
        scope.launch {
            AppUpdateManager.checkForAppUpdate(
                context = context,
                notifyUser = true,
            ).onSuccess { found ->
                updateCheckMessage = if (found != null) {
                    "Update v${found.versionName} ready to install above!"
                } else {
                    "You are on the latest release (v${BuildConfig.VERSION_NAME})."
                }
            }.onFailure { err ->
                updateCheckMessage = "Update check failed: ${err.localizedMessage ?: "offline"}"
            }
            isCheckingUpdates = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Illustrated Hero Banner with Live Version Badge
        GuideHeroCard()

        // Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GuideFilter.entries.forEach { tab ->
                val selected = tab == activeFilter
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) colors.primary else colors.surfaceVariant)
                        .border(
                            1.dp,
                            if (selected) colors.primary else colors.outlineVariant,
                            RoundedCornerShape(999.dp),
                        )
                        .clickable { activeFilterName = tab.name }
                        .padding(horizontal = 14.dp)
                        .testTag("guide_filter_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }

        // Live App Update Banner (when a newer GitHub release is available)
        AppUpdateBannerCard(
            onCheckNowRequested = { triggerManualUpdateCheck() },
            isChecking = isCheckingUpdates,
        )

        if (showShowcase) {
            GuideShowcaseGallerySection()
        }

        if (showFeatures) {
            FeaturesSection()
        }

        if (showHowTo) {
            HowToSection(
                isImeEnabled = isImeEnabled,
                isImeSelected = isImeSelected,
                onOpenImeSettings = onOpenImeSettings,
                onShowImePicker = onShowImePicker,
                onOpenScanner = onOpenScanner,
                onOpenSettingsTab = onOpenSettingsTab,
            )
        }

        if (showCompanion) {
            CompanionEcosystemSection()
        }

        // Live Build, Update Check & Privacy Info Card
        AppVersionCard(
            isCheckingUpdates = isCheckingUpdates,
            updateCheckMessage = updateCheckMessage,
            onCheckUpdates = { triggerManualUpdateCheck() },
        )

        // Dynamic Island Concept Credit (Nochu by u/Abster2970 on r/SideProject)
        DynamicIslandCreditCard()

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun GuideHeroCard() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(22.dp)),
    ) {
        GuideArtwork(
            resId = R.drawable.img_guide_keyboard_overview_1798728235184,
            contentDescription = "KeyScribe keyboard and toolbar overview illustration",
            aspectRatio = 16f / 9f,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xD9070C17),
                        ),
                        startY = 80f,
                    )
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "KeyScribe Guide",
                    fontFamily = DisplayFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF38BDF8).copy(alpha = 0.24f))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFBAE6FD),
                    )
                }
            }
            Text(
                text = "Smart keyboard, Dynamic Island notch, swipe gestures, 44 expression packs & offline OCR scanner.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE2E8F0),
            )
        }
    }
}

@Composable
private fun FeaturesSection() {
    val features = listOf(
        GuideFeatureItem(
            title = "Style Presets & T9",
            summary = "Switch between Google, Samsung, iOS, Fleksy, and T9 nine-key layouts, plus custom key and toolbar heights.",
            icon = Icons.Filled.Tune,
        ),
        GuideFeatureItem(
            title = "Quick Paste & Prompter",
            summary = "One-tap Quick Paste in the toolbar with a mini preview pill that clears automatically after pasting.",
            icon = Icons.Filled.ContentPaste,
        ),
        GuideFeatureItem(
            title = "Multi-Clip Manager",
            summary = "Save and search clips, export selected or all items to compatible note apps, then keep them here or remove them from KeyScribe.",
            icon = Icons.Filled.Keyboard,
        ),
        GuideFeatureItem(
            title = "Scanner-to-PDF Studio",
            summary = "Capture or import photos, scan QR/barcodes, run on-device OCR, and export images or searchable PDFs with editing and redaction tools.",
            icon = Icons.Filled.DocumentScanner,
        ),
        GuideFeatureItem(
            title = "Offline Math & On-Device OCR",
            summary = "OCR, QR/barcode, handwriting, and messy-handwriting math solving run locally. Offline EN↔ID translation remains planned.",
            icon = Icons.Filled.OfflineBolt,
        ),
        GuideFeatureItem(
            title = "Flexible Export & Security",
            summary = "Smart filenames, watermark-free PDF/DOCX/TXT/JPG export, AES-128 password lock, and encrypted on-device storage.",
            icon = Icons.Filled.Lock,
        ),
        GuideFeatureItem(
            title = "Floating Desktop Notch HUD",
            summary = "Pull-off camera cutout capsule with live telemetry strip plus Actions, 8 live Toggles & Status tabs.",
            icon = Icons.Filled.AutoFixHigh,
        ),
        GuideFeatureItem(
            title = "Wireless Laptop & TV Controller",
            summary = "Use phone/tablet as Trackpad, Numpad, Smart TV D-Pad, Dual-Stick Joypad or Keyboard over Bluetooth HID & Wi-Fi LAN.",
            icon = Icons.Filled.Gamepad,
        ),
        GuideFeatureItem(
            title = "Gen Z Dictionary & 44 Packs",
            summary = "Custom shortcuts, auto-correct with Indonesian Gen Z slang, plus 44 emoji, kaomoji & animated Nano Banana GIF packs.",
            icon = Icons.Filled.Language,
        ),
        GuideFeatureItem(
            title = "Precision Trackpad Mode",
            summary = "Swipe cursor control with Char/Word/Line modes, Fine/Med/Fast presets, axis lock, quick word selection & live selection count.",
            icon = Icons.Filled.Tune,
        ),
        GuideFeatureItem(
            title = "Voice Dictation (ID & EN + Packs)",
            summary = "Direct QWERTY mic key with built-in Indonesian & English spoken commands plus downloadable offline packs for other languages.",
            icon = Icons.Filled.Language,
        ),
        GuideFeatureItem(
            title = "Resilient Gemini Model Switcher",
            summary = "Auto-failover across Hydrogen, Helium, 3.8 Flash & 3.5 Lite plus Custom Model IDs & live REST discovery.",
            icon = Icons.Filled.AutoAwesome,
        ),
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideSectionHeading(
            title = "What KeyScribe Does",
            subtitle = "Offline-first tools built right into your keyboard",
            icon = Icons.Filled.AutoAwesome,
        )
        features.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { item ->
                    GuideFeatureCard(item = item, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GuideFeatureCard(
    item: GuideFeatureItem,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = item.title,
            fontFamily = DisplayFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
        Text(
            text = item.summary,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun HowToSection(
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenSettingsTab: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GuideSectionHeading(
            title = "How to Use KeyScribe",
            subtitle = "Quick visual guides to get started fast",
            icon = Icons.Filled.AutoFixHigh,
        )

        // Step 1: Live Keyboard Setup
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GuideStepHeader(
                stepNumber = "1",
                title = "Enable & Customize Your Keyboard",
                done = isImeEnabled && isImeSelected,
            )
            Text(
                text = "Turn on KeyScribe in Android Settings, pick it as your active keyboard, then open Settings → Layout & Style to choose Gboard, Samsung, iOS, Fleksy, or T9 sizing.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isImeEnabled) {
                    Button(
                        onClick = onOpenImeSettings,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guide_enable_ime_btn"),
                    ) {
                        Text("Enable IME", fontSize = 12.sp)
                    }
                } else if (!isImeSelected) {
                    Button(
                        onClick = onShowImePicker,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guide_select_ime_btn"),
                    ) {
                        Text("Select Keyboard", fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = onOpenSettingsTab,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guide_open_settings_btn"),
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Settings", fontSize = 12.sp)
                }
            }
        }

        // Step 2: Illustrated Clipboard Guide
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GuideArtwork(
                resId = R.drawable.img_guide_clipboard_flow_1798728235780,
                contentDescription = "Diagram showing pinned and recent clipboard snippets flowing into a message input",
                aspectRatio = 4f / 3f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp)),
            )
            GuideStepHeader(stepNumber = "2", title = "Copy, Pin & Quick-Paste Clips", done = false)
            BulletTip("Copy text anywhere — a mini prompter appears on the toolbar and disappears right after pasting.")
            BulletTip("Open the Clips panel to toggle history ON/OFF, pin favorite items to the top, search snippets, or clear unpinned clips safely.")
            BulletTip("Password fields, incognito mode, and sensitive Android clips are skipped automatically.")
        }

        // Step 3: Illustrated Scanner-to-PDF Guide
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GuideArtwork(
                resId = R.drawable.img_guide_scanner_pdf_1798728236142,
                contentDescription = "Diagram of smartphone scanning a curved book page into a crisp searchable PDF with signature and lock",
                aspectRatio = 4f / 3f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp)),
            )
            GuideStepHeader(stepNumber = "3", title = "Scan, Clean, Sign & Export PDFs", done = false)
            BulletTip("Capture multiple pages in a batch, then reorder, rotate, crop, or enable Book De-warp for curved pages.")
            BulletTip("Use Magic Eraser to blend out fingers/stains, or open Sign/Mark to highlight, add your saved signature, or blackout sensitive text.")
            BulletTip("Tap AI Packs inside the scanner to download extra offline OCR or handwriting models, then export PDF, DOCX, TXT, or JPG with optional AES-128 password lock.")
            Button(
                onClick = onOpenScanner,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("guide_open_scanner_btn"),
            ) {
                Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Try Smart Scanner")
            }
        }

        // Step 4: Wireless Laptop & Smart TV Controller
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GuideStepHeader(
                stepNumber = "4",
                title = "Control Your Laptop or Smart TV Wirelessly",
                done = false,
            )
            BulletTip("Open the Trackpad tool on the keyboard or launch Remote Studio on tablets for a side-by-side split view.")
            BulletTip("Switch effortlessly between Mouse/Trackpad, Numpad, Smart TV D-Pad + Media Keys, Dual-Stick Joypad, and Keyboard.")
            BulletTip("Pair over Bluetooth HID or use Wi-Fi LAN with the copyable Python receiver script inside the Host Sheet.")
        }
    }
}

@Composable
private fun CompanionEcosystemSection() {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GuideSectionHeading(
            title = "Companion Apps: Lectio Suite",
            subtitle = "Designed to pair with your reading & web workflow",
            icon = Icons.AutoMirrored.Filled.MenuBook,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GuideArtwork(
                resId = R.drawable.img_guide_lectio_ecosystem_1798728235184,
                contentDescription = "Phone keyboard and scanner connected to a web reader PWA laptop",
                aspectRatio = 16f / 9f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp)),
            )

            CompanionAppRow(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                title = "Lectio (Mobile App)",
                description = "Your companion reader and knowledge app. Capture pages, quotes, and OCR notes effortlessly in KeyScribe so you can study and organize them inside Lectio.",
            )
            CompanionAppRow(
                icon = Icons.Filled.Language,
                title = "Lectio Web PWA",
                description = "Access the same reading and note workflow from desktop or tablet browsers — great for reviewing exported PDFs, DOCX files, and OCR snippets on a larger screen.",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.secondaryContainer.copy(alpha = 0.5f))
                    .border(1.dp, colors.secondary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = colors.secondary,
                    modifier = Modifier.size(18.dp).padding(top = 2.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Direct Data Compatibility · Pending",
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "Matching Lectio's exact file naming pattern, database schema, and folder structure is queued for a future update. Until then, use Share / Cloud or Save As to pass PDFs, DOCX, TXT, and images cleanly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompanionAppRow(
    icon: ImageVector,
    title: String,
    description: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontFamily = DisplayFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppVersionCard(
    isCheckingUpdates: Boolean,
    updateCheckMessage: String?,
    onCheckUpdates: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "KeyScribe v${BuildConfig.VERSION_NAME} · Code ${BuildConfig.VERSION_CODE}",
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(
                    text = "Product version names the release; Code orders Android updates. The -debug suffix marks a test build.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "Google on-device tools handle supported OCR and barcode tasks. Gemini is optional online AI and runs only when enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "Build type: ${BuildConfig.BUILD_TYPE} · Package: ${BuildConfig.APPLICATION_ID}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        OutlinedButton(
            onClick = onCheckUpdates,
            enabled = !isCheckingUpdates,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("guide_check_updates_btn"),
        ) {
            if (isCheckingUpdates) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isCheckingUpdates) "Checking GitHub Releases..." else "Check for App Updates", fontSize = 12.sp)
        }
        updateCheckMessage?.let { msg ->
            Text(
                text = msg,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.primary,
            )
        }
    }
}

@Composable
private fun DynamicIslandCreditCard() {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("guide_notch_credit_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.notch_credit_title),
                fontFamily = DisplayFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
        }
        Text(
            text = stringResource(R.string.notch_credit_body),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = "https://nochu.app/ · https://www.reddit.com/user/Abster2970/",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = colors.primary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://nochu.app/"))
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("guide_notch_site_link"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.notch_credit_site_label), fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.reddit.com/user/Abster2970/"),
                    )
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("guide_notch_creator_link"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.notch_credit_creator_label), fontSize = 11.sp)
            }
        }
        OutlinedButton(
            onClick = {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.reddit.com/r/windowsapps/comments/1yuhb02/i_made_a_notch_for_windows_you_can_pull_off_fling/"),
                )
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("guide_notch_credit_link"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.notch_credit_link_label), fontSize = 12.sp)
        }
    }
}

@Composable
private fun GuideSectionHeading(
    title: String,
    subtitle: String,
    icon: ImageVector,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
        }
        Column {
            Text(
                text = title,
                fontFamily = DisplayFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GuideStepHeader(
    stepNumber: String,
    title: String,
    done: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (done) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Step completed",
                tint = colors.tertiary,
                modifier = Modifier.size(26.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stepNumber,
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary,
                )
            }
        }
        Text(
            text = title,
            fontFamily = DisplayFontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
    }
}

@Composable
private fun BulletTip(text: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "•",
            fontFamily = MonoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = colors.primary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun GuideArtwork(
    resId: Int,
    contentDescription: String,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(resId)
    } else {
        null
    }
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = ContentScale.Crop,
        modifier = modifier.aspectRatio(aspectRatio),
    )
}
