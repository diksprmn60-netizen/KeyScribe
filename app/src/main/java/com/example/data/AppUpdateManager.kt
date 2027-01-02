package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.media.DirectMediaDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "AppUpdateManager"

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Int?,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String,
    val apkSizeBytes: Long,
    val isPrerelease: Boolean,
    val buildIdentifier: String,
)

sealed interface AppUpdateInstallState {
    data object Idle : AppUpdateInstallState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateInstallState

    data class NeedsInstallPermission(
        val apkFilePath: String,
        val versionLabel: String,
    ) : AppUpdateInstallState

    data class ReadyToInstall(
        val apkFilePath: String,
        val versionLabel: String,
    ) : AppUpdateInstallState

    data class Error(val message: String) : AppUpdateInstallState
}

/**
 * Checks public GitHub Releases (`diksprmn60-netizen/KeyScribe`), posts Android update
 * notifications when a newer APK is available, downloads the APK securely over HTTPS,
 * and hands off installation to the system Android Package Installer.
 */
object AppUpdateManager {

    const val GITHUB_RELEASES_API =
        "https://api.github.com/repos/diksprmn60-netizen/KeyScribe/releases?per_page=8"
    const val GITHUB_RELEASES_PAGE =
        "https://github.com/diksprmn60-netizen/KeyScribe/releases"
    const val UPDATE_CHANNEL_ID = "keyscribe_app_updates"
    const val UPDATE_NOTIFICATION_ID = 4201
    private const val MAX_APK_BYTES = 220L * 1024L * 1024L
    private const val MAX_REDIRECTS = 5

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _installState = MutableStateFlow<AppUpdateInstallState>(AppUpdateInstallState.Idle)
    val installState: StateFlow<AppUpdateInstallState> = _installState.asStateFlow()

    private var lastNotifiedIdentifier: String? = null

    fun clearInstallError() {
        if (_installState.value is AppUpdateInstallState.Error) {
            _installState.value = AppUpdateInstallState.Idle
        }
    }

    fun dismissAvailableBanner() {
        _availableUpdate.value = null
    }

    suspend fun checkForAppUpdate(
        context: Context,
        installedVersionName: String = BuildConfig.VERSION_NAME,
        installedVersionCode: Int = BuildConfig.VERSION_CODE,
        notifyUser: Boolean = true,
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonBody = fetchTextWithPublicHttps(GITHUB_RELEASES_API)
            val parsed = parseLatestAvailableUpdate(
                releasesJson = jsonBody,
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
            )
            _availableUpdate.value = parsed
            if (parsed != null && notifyUser && lastNotifiedIdentifier != parsed.buildIdentifier) {
                lastNotifiedIdentifier = parsed.buildIdentifier
                notifyUpdateAvailable(context, parsed)
            }
            parsed
        }
    }

    /**
     * Pure parser evaluating GitHub Releases JSON against installed SemVer and `versionCode`.
     * Handles both tagged stable releases (`v1.3.0`) and `debug-latest` CI prereleases.
     */
    fun parseLatestAvailableUpdate(
        releasesJson: String,
        installedVersionName: String,
        installedVersionCode: Int,
    ): AppUpdateInfo? {
        val trimmed = releasesJson.trim()
        if (trimmed.isEmpty()) return null
        val releases = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONArray().put(JSONObject(trimmed))
        }

        val installedIsDebug = installedVersionName.contains("debug", ignoreCase = true)
        val installedBaseVer = extractBaseSemVer(installedVersionName)
        var bestCandidate: AppUpdateInfo? = null

        for (i in 0 until releases.length()) {
            val rel = releases.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false)) continue

            val tagName = rel.optString("tag_name", "").trim()
            val prerelease = rel.optBoolean("prerelease", false)
            val body = rel.optString("body", "")
            val title = rel.optString("name", tagName).ifBlank { "KeyScribe Update" }
            val htmlUrl = rel.optString("html_url", GITHUB_RELEASES_PAGE)

            val assets = rel.optJSONArray("assets") ?: continue
            var chosenAssetUrl = ""
            var chosenAssetSize = 0L
            for (a in 0 until assets.length()) {
                val asset = assets.optJSONObject(a) ?: continue
                val assetName = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (assetName.endsWith(".apk", ignoreCase = true) &&
                    DirectMediaDownloader.validatePublicHttpsUrl(url) != null
                ) {
                    if (assetName.contains("debug-latest", ignoreCase = true) || chosenAssetUrl.isEmpty()) {
                        chosenAssetUrl = url
                        chosenAssetSize = asset.optLong("size", 0L)
                    }
                }
            }
            if (chosenAssetUrl.isEmpty()) continue

            val bodyVersion = Regex("(?im)^Version:\\s*([^\\r\\n]+)")
                .find(body)?.groupValues?.getOrNull(1)?.trim()
            val bodyVersionCode = Regex("(?im)^Version code:\\s*(\\d+)")
                .find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val ciRun = Regex("(?im)^CI run number:\\s*(\\d+)")
                .find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()

            val candidateVersionRaw = when {
                !bodyVersion.isNullOrBlank() -> bodyVersion
                tagName.equals("debug-latest", ignoreCase = true) -> installedBaseVer
                else -> tagName.removePrefix("v").removePrefix("V")
            }
            val candidateBaseVer = extractBaseSemVer(candidateVersionRaw)
            val semVerCompare = compareSemVer(candidateBaseVer, installedBaseVer)

            val isNewer = when {
                prerelease && !installedIsDebug -> false
                semVerCompare > 0 -> true
                semVerCompare == 0 && bodyVersionCode != null && bodyVersionCode > installedVersionCode -> true
                else -> false
            }

            if (isNewer) {
                val identifier = buildString {
                    append(tagName.ifBlank { candidateVersionRaw })
                    if (bodyVersionCode != null) append("-c$bodyVersionCode")
                    if (ciRun != null) append("-r$ciRun")
                }
                val info = AppUpdateInfo(
                    versionName = candidateVersionRaw,
                    versionCode = bodyVersionCode,
                    releaseTitle = title,
                    releaseNotes = body.trim().take(500),
                    apkDownloadUrl = chosenAssetUrl,
                    releasePageUrl = htmlUrl,
                    apkSizeBytes = chosenAssetSize,
                    isPrerelease = prerelease,
                    buildIdentifier = identifier,
                )
                if (bestCandidate == null ||
                    compareSemVer(
                        extractBaseSemVer(info.versionName),
                        extractBaseSemVer(bestCandidate.versionName),
                    ) > 0 ||
                    ((info.versionCode ?: 0) > (bestCandidate.versionCode ?: 0))
                ) {
                    bestCandidate = info
                }
            }
        }
        return bestCandidate
    }

    fun notifyUpdateAvailable(context: Context, update: AppUpdateInfo) {
        ensureNotificationChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openSettingsIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_start_tab", "SETTINGS")
            putExtra("extra_open_update", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            openSettingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val sizeText = if (update.apkSizeBytes > 0L) {
            " · ${String.format("%.1f MB", update.apkSizeBytes / (1024.0 * 1024.0))}"
        } else {
            ""
        }
        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("KeyScribe Update Ready: v${update.versionName}")
            .setContentText("Tap to download and install the new build$sizeText.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "${update.releaseTitle}$sizeText — tap to download and install directly from Settings or Guide."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
        }.onFailure { err ->
            Log.w(TAG, "Unable to display update notification", err)
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        update: AppUpdateInfo,
    ) = withContext(Dispatchers.IO) {
        val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
        val partFile = File(updatesDir, "KeyScribe-update.apk.part")
        val targetFile = File(updatesDir, "KeyScribe-update.apk")

        _installState.value = AppUpdateInstallState.Downloading(0, 0L, update.apkSizeBytes)
        try {
            var currentUrl: URL = DirectMediaDownloader.validatePublicHttpsUrl(update.apkDownloadUrl)
                ?: throw IllegalArgumentException("Blocked unsafe APK download URL.")

            var conn: HttpURLConnection? = null
            var hops = 0
            try {
                while (hops <= MAX_REDIRECTS) {
                    conn?.disconnect()
                    conn = (currentUrl.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 35_000
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
                        setRequestProperty("User-Agent", "KeyScribe-Android/${BuildConfig.VERSION_NAME}")
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location").orEmpty()
                        currentUrl = DirectMediaDownloader.validatePublicHttpsUrl(location)
                            ?: throw IllegalArgumentException("Blocked redirect to unsafe URL.")
                        hops++
                        continue
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("Download failed (HTTP $code).")
                    }
                    break
                }
                if (hops > MAX_REDIRECTS) {
                    throw IllegalStateException("Too many redirects while downloading APK.")
                }

                val activeConn = conn ?: throw IllegalStateException("Connection failed.")
                val headerTotal = activeConn.contentLengthLong.takeIf { it > 0L } ?: update.apkSizeBytes
                if (headerTotal > MAX_APK_BYTES) {
                    throw IllegalStateException("APK exceeds maximum allowed size.")
                }

                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                activeConn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        var read = input.read(buffer)
                        var checkedHeader = false
                        while (read != -1) {
                            if (!checkedHeader && read >= 2) {
                                if (buffer[0] != 0x50.toByte() || buffer[1] != 0x4B.toByte()) {
                                    throw IllegalStateException("Downloaded file is not a valid Android APK archive.")
                                }
                                checkedHeader = true
                            }
                            downloaded += read
                            if (downloaded > MAX_APK_BYTES) {
                                throw IllegalStateException("APK download exceeded size cap.")
                            }
                            output.write(buffer, 0, read)
                            val pct = if (headerTotal > 0L) {
                                ((downloaded * 100L) / headerTotal).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            _installState.value = AppUpdateInstallState.Downloading(
                                progressPercent = pct,
                                downloadedBytes = downloaded,
                                totalBytes = headerTotal,
                            )
                            read = input.read(buffer)
                        }
                    }
                }
            } finally {
                conn?.disconnect()
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            withContext(Dispatchers.Main) {
                triggerApkInstall(context, targetFile, update.versionName)
            }
        } catch (e: Exception) {
            partFile.delete()
            Log.e(TAG, "Failed to download APK update", e)
            _installState.value = AppUpdateInstallState.Error(
                e.localizedMessage ?: "Failed to download update APK."
            )
        }
    }

    fun triggerApkInstall(
        context: Context,
        apkFile: File,
        versionLabel: String,
    ) {
        if (!apkFile.isFile) {
            _installState.value = AppUpdateInstallState.Error("Downloaded APK file was not found.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _installState.value = AppUpdateInstallState.NeedsInstallPermission(
                apkFilePath = apkFile.absolutePath,
                versionLabel = versionLabel,
            )
            return
        }

        val apkUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(installIntent)
            _installState.value = AppUpdateInstallState.ReadyToInstall(
                apkFilePath = apkFile.absolutePath,
                versionLabel = versionLabel,
            )
        }.onFailure { err ->
            _installState.value = AppUpdateInstallState.Error(
                err.localizedMessage ?: "Could not launch Android package installer."
            )
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(UPDATE_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    UPDATE_CHANNEL_ID,
                    "KeyScribe App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Notifies when a new KeyScribe APK release is ready to install."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun fetchTextWithPublicHttps(urlString: String): String {
        val safeUrl = DirectMediaDownloader.validatePublicHttpsUrl(urlString)
            ?: throw IllegalArgumentException("Blocked unsafe release endpoint.")
        val conn = (safeUrl.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 10_000
            requestMethod = "GET"
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "KeyScribe-Android/${BuildConfig.VERSION_NAME}")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub Releases returned HTTP $code.")
            }
            val maxBytes = 512 * 1024
            val buffer = ByteArray(4096)
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                var read = input.read(buffer)
                while (read != -1) {
                    if (out.size() + read > maxBytes) {
                        throw IllegalStateException("Release metadata exceeded size limit.")
                    }
                    out.write(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
            out.toString(Charsets.UTF_8.name())
        } finally {
            conn.disconnect()
        }
    }

    internal fun extractBaseSemVer(raw: String): String {
        val match = Regex("(\\d+\\.\\d+(?:\\.\\d+)?)").find(raw)
        return match?.groupValues?.getOrNull(1) ?: "0.0.0"
    }

    internal fun compareSemVer(a: String, b: String): Int {
        val pa = a.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
