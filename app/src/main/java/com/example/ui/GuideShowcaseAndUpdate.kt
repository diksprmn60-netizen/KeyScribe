package com.example.ui

import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import androidx.annotation.DrawableRes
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppUpdateInfo
import com.example.data.AppUpdateInstallState
import com.example.data.AppUpdateManager
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class GuideShowcaseMedia(
    val id: String,
    @param:DrawableRes val resId: Int,
    val title: String,
    val subtitle: String,
    val badge: String,
    val aspectRatio: Float,
    val isAnimatedGif: Boolean,
)

private val GUIDE_ANIMATED_DEMOS = listOf(
    GuideShowcaseMedia(
        id = "gif_notch",
        resId = R.drawable.guide_demo_desktop_notch,
        title = "Desktop Notch HUD & Live Telemetry",
        subtitle = "Pull-off camera cutout capsule with Actions, 8 live Toggles, and Status telemetry",
        badge = "ANIMATED GIF",
        aspectRatio = 16f / 9f,
        isAnimatedGif = true,
    ),
    GuideShowcaseMedia(
        id = "gif_remote",
        resId = R.drawable.guide_demo_wireless_controller,
        title = "Wireless Controller (Bluetooth HID & Wi-Fi LAN)",
        subtitle = "Trackpad, Numpad, Smart TV D-Pad, Dual-Stick Joypad & Keyboard for Laptop/TV",
        badge = "ANIMATED GIF",
        aspectRatio = 16f / 9f,
        isAnimatedGif = true,
    ),
    GuideShowcaseMedia(
        id = "gif_packs",
        resId = R.drawable.guide_demo_scanner_packs,
        title = "Scanner OCR, Clipboard & 44 Nano Banana Packs",
        subtitle = "ML Kit OCR crop, Pinned/Recent clips grid & Indonesian Nano Banana GIF stickers",
        badge = "ANIMATED GIF",
        aspectRatio = 16f / 9f,
        isAnimatedGif = true,
    ),
)

private val GUIDE_SCREENSHOTS = listOf(
    GuideShowcaseMedia(
        id = "ss_phone",
        resId = R.drawable.guide_ss_phone_notch_keyboard,
        title = "Phone Portrait — Notch HUD & Sticker Strip",
        subtitle = "Compact mobile layout with top Notch HUD, quick-paste strip & Nano Banana stickers",
        badge = "PHONE",
        aspectRatio = 9f / 16f,
        isAnimatedGif = false,
    ),
    GuideShowcaseMedia(
        id = "ss_tablet_remote",
        resId = R.drawable.guide_ss_tablet_remote_studio,
        title = "Tablet Split View — Wireless Remote Studio",
        subtitle = "Wide screen layout pairing host presets, multi-touch trackpad & TV D-Pad / Joypad",
        badge = "TABLET",
        aspectRatio = 16f / 9f,
        isAnimatedGif = false,
    ),
    GuideShowcaseMedia(
        id = "ss_tablet_scanner",
        resId = R.drawable.guide_ss_tablet_scanner_decks,
        title = "Tablet 3-Column — Pro Scanner & Settings",
        subtitle = "4-corner crop, permanent Redaction Box, Signature Stamp, AES-256 vault & PDF/DOCX export",
        badge = "TABLET",
        aspectRatio = 16f / 9f,
        isAnimatedGif = false,
    ),
)

@Composable
fun GuideShowcaseGallerySection() {
    val colors = MaterialTheme.colorScheme
    var selectedMedia by remember { mutableStateOf<GuideShowcaseMedia?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("guide_showcase_gallery"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                Icon(Icons.Filled.Movie, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(
                    text = "Animated Demos & Device Screenshots",
                    fontFamily = DisplayFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
                Text(
                    text = "Illustrative Phone & Tablet showcases — tap any preview to expand",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // 1. Looping Animated GIF Feature Walkthroughs
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GUIDE_ANIMATED_DEMOS.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(18.dp))
                        .clickable { selectedMedia = item }
                        .padding(12.dp)
                        .testTag("guide_media_${item.id}"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp)),
                    ) {
                        GuideAnimatedGif(
                            resId = item.resId,
                            contentDescription = item.title,
                            aspectRatio = item.aspectRatio,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ShowcaseBadge(
                            label = item.badge,
                            icon = Icons.Filled.PlayCircle,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp),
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
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        // 2. Phone & Tablet Screenshots Horizontal Carousel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GUIDE_SCREENSHOTS.forEach { item ->
                val cardWidth = if (item.aspectRatio < 1f) 185.dp else 300.dp
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(18.dp))
                        .clickable { selectedMedia = item }
                        .padding(10.dp)
                        .testTag("guide_media_${item.id}"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(175.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant),
                    ) {
                        GuideStaticArtwork(
                            resId = item.resId,
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxSize(),
                        )
                        ShowcaseBadge(
                            label = item.badge,
                            icon = if (item.badge == "PHONE") Icons.Filled.PhoneAndroid else Icons.Filled.TabletAndroid,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp),
                        )
                    }
                    Text(
                        text = item.title,
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }

    selectedMedia?.let { active ->
        Dialog(
            onDismissRequest = { selectedMedia = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEB050811))
                    .padding(16.dp),
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShowcaseBadge(
                            label = "${active.badge} · ILLUSTRATIVE",
                            icon = if (active.isAnimatedGif) Icons.Filled.Movie else Icons.Filled.TabletAndroid,
                        )
                        IconButton(
                            onClick = { selectedMedia = null },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .testTag("guide_lightbox_close"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = Color.White)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp)),
                    ) {
                        if (active.isAnimatedGif) {
                            GuideAnimatedGif(
                                resId = active.resId,
                                contentDescription = active.title,
                                aspectRatio = active.aspectRatio,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            GuideStaticArtwork(
                                resId = active.resId,
                                contentDescription = active.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(active.aspectRatio),
                            )
                        }
                    }

                    Text(
                        text = active.title,
                        fontFamily = DisplayFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = active.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShowcaseBadge(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xCC0B1220))
            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(12.dp))
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFE0F2FE),
        )
    }
}

@Composable
fun GuideStaticArtwork(
    @DrawableRes resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = contentScale,
        modifier = modifier,
    )
}

@Composable
fun GuideAnimatedGif(
    @DrawableRes resId: Int,
    contentDescription: String,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current

    if (isInspection || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        GuideStaticArtwork(
            resId = resId,
            contentDescription = contentDescription,
            modifier = modifier.aspectRatio(aspectRatio),
        )
        return
    }

    var decodedDrawable by remember(resId) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(resId) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val source = ImageDecoder.createSource(context.resources, resId)
                ImageDecoder.decodeDrawable(source)
            }.getOrNull()
        }
        decodedDrawable = loaded
    }

    val activeDrawable = decodedDrawable
    if (activeDrawable == null) {
        GuideStaticArtwork(
            resId = resId,
            contentDescription = contentDescription,
            modifier = modifier.aspectRatio(aspectRatio),
        )
    } else {
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    this.contentDescription = contentDescription
                }
            },
            update = { imageView ->
                imageView.contentDescription = contentDescription
                if (imageView.drawable !== activeDrawable) {
                    imageView.setImageDrawable(activeDrawable)
                }
                (activeDrawable as? AnimatedImageDrawable)?.let { anim ->
                    anim.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    if (!anim.isRunning) anim.start()
                }
            },
            modifier = modifier.aspectRatio(aspectRatio),
        )
    }
}

/**
 * Shared live update banner / installer card showing available GitHub APK updates,
 * download progress, unknown-apps permission prompt, and direct Android PackageInstaller trigger.
 */
@Composable
fun AppUpdateBannerCard(
    compact: Boolean = false,
    onCheckNowRequested: (() -> Unit)? = null,
    isChecking: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val availableUpdate by AppUpdateManager.availableUpdate.collectAsStateWithLifecycle()
    val installState by AppUpdateManager.installState.collectAsStateWithLifecycle()

    val update = availableUpdate ?: return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.primaryContainer.copy(alpha = 0.55f))
            .border(1.dp, colors.primary.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .padding(if (compact) 12.dp else 14.dp)
            .testTag("app_update_banner_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = "Update available",
                tint = colors.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "New KeyScribe Update: v${update.versionName}",
                    fontFamily = DisplayFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
                val sizeLabel = if (update.apkSizeBytes > 0L) {
                    " · ${String.format("%.1f MB", update.apkSizeBytes / (1024.0 * 1024.0))}"
                } else {
                    ""
                }
                Text(
                    text = "${update.releaseTitle}$sizeLabel",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            if (onCheckNowRequested != null) {
                IconButton(
                    onClick = onCheckNowRequested,
                    enabled = !isChecking,
                    modifier = Modifier.testTag("app_update_recheck_button"),
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Re-check updates")
                    }
                }
            }
        }

        if (!compact && update.releaseNotes.isNotBlank()) {
            Text(
                text = update.releaseNotes,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 4,
            )
        }

        if (update.isPrerelease) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = colors.secondary, modifier = Modifier.size(14.dp))
                Text(
                    text = "CI debug builds use ephemeral keys: if Android rejects an in-place update, uninstall the old build first.",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = colors.secondary,
                )
            }
        }

        when (val state = installState) {
            is AppUpdateInstallState.Downloading -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Downloading APK... ${state.progressPercent}% (${state.downloadedBytes / (1024 * 1024)} MB)",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = colors.primary,
                    )
                }
            }
            is AppUpdateInstallState.NeedsInstallPermission -> {
                Text(
                    text = "Grant 'Install unknown apps' for KeyScribe, then tap Install APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { AppUpdateManager.openUnknownSourcesSettings(context) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("app_update_grant_install_perm"),
                    ) {
                        Text("Allow Install Permission", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            AppUpdateManager.triggerApkInstall(context, File(state.apkFilePath), state.versionLabel)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("app_update_resume_install"),
                    ) {
                        Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Install APK", fontSize = 12.sp)
                    }
                }
            }
            is AppUpdateInstallState.ReadyToInstall -> {
                Button(
                    onClick = {
                        AppUpdateManager.triggerApkInstall(context, File(state.apkFilePath), state.versionLabel)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("app_update_launch_installer"),
                ) {
                    Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Launch Installer (v${state.versionLabel})", fontSize = 12.sp)
                }
            }
            is AppUpdateInstallState.Error -> {
                Text(
                    text = state.message,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.error,
                )
                UpdateDownloadButtonsRow(
                    update = update,
                    onDownloadClick = {
                        AppUpdateManager.clearInstallError()
                        scope.launch { AppUpdateManager.downloadAndInstall(context, update) }
                    },
                )
            }
            AppUpdateInstallState.Idle -> {
                UpdateDownloadButtonsRow(
                    update = update,
                    onDownloadClick = {
                        scope.launch { AppUpdateManager.downloadAndInstall(context, update) }
                    },
                )
            }
        }
    }
}

@Composable
private fun UpdateDownloadButtonsRow(
    update: AppUpdateInfo,
    onDownloadClick: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onDownloadClick,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("app_update_download_install_button"),
        ) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Download & Install", fontSize = 12.sp)
        }
        OutlinedButton(
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                }
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("app_update_open_release_page"),
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open GitHub release page", modifier = Modifier.size(16.dp))
        }
    }
}
