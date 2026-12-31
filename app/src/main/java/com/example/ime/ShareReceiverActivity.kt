package com.example.ime

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.MainActivity
import com.example.data.ClipboardVaultRepository
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.KeyScribeDatabase
import com.example.data.SettingsRepository
import com.example.media.DirectMediaDownloader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Transparent system integration target:
 * - ACTION_SEND (text, direct media link, image, video, any file) -> stages in offline Clipboard Vault
 * - ACTION_PROCESS_TEXT -> sends selected text to Math Solver in MainActivity
 */
class ShareReceiverActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.action) {
            Intent.ACTION_PROCESS_TEXT -> handleProcessText(intent)
            Intent.ACTION_SEND -> handleShareSend(intent)
            else -> finish()
        }
    }

    private fun handleProcessText(src: Intent) {
        val selected = src.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        if (selected.isNotEmpty()) {
            ImeEventBus.emit(ImeBridgeEvent.MathProcessTextRequested(selected))
            val launch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(launch)
        }
        finish()
    }

    private fun handleShareSend(src: Intent) {
        val vault = ClipboardVaultRepository(
            this,
            KeyScribeDatabase.getInstance(this).clipboardDao(),
        )
        val settingsRepo = SettingsRepository(this)
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            src.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            src.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val sharedText = src.getStringExtra(Intent.EXTRA_TEXT)?.trim()

        lifecycleScope.launch {
            try {
                val settings = settingsRepo.settingsFlow.first()
                if (streamUri != null) {
                    val res = vault.importUri(streamUri, totalLimitMb = settings.totalVaultLimitMb)
                    res.onSuccess { item ->
                        ImeEventBus.emit(ImeBridgeEvent.ClipboardItemImported(item))
                    }.onFailure { err ->
                        ImeEventBus.emit(
                            ImeBridgeEvent.BridgeError(err.localizedMessage ?: "Failed saving shared file.")
                        )
                    }
                } else if (!sharedText.isNullOrEmpty()) {
                    if (DirectMediaDownloader.looksLikeDirectMediaUrl(sharedText)) {
                        val downloader = DirectMediaDownloader(this@ShareReceiverActivity, vault)
                        downloader.downloadToVault(
                            rawUrl = sharedText,
                            autoSaveToFolder = settings.autoSaveDownloadsToFolders,
                            totalLimitMb = settings.totalVaultLimitMb,
                        ).onSuccess { item ->
                            ImeEventBus.emit(ImeBridgeEvent.ClipboardItemImported(item))
                        }.onFailure {
                            // Fall back to keeping the link as a text clip so the user never loses it
                            vault.saveText(sharedText, title = src.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty())
                        }
                    } else {
                        vault.saveText(sharedText, title = src.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty())
                    }
                }
            } finally {
                finish()
            }
        }
    }
}
