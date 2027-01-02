package com.example.ime

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KeyboardSettings
import com.example.data.KeyboardThemeMode
import com.example.data.SettingsRepository
import com.example.remote.RemoteInputRouter
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.KeyScribeTheme

/**
 * Full-screen landscape/portrait adaptive remote controller studio for two-thumb Joypad play,
 * Smart TV D-Pad navigation, and Laptop Mouse + Numpad split view.
 */
class RemoteConsoleActivity : ComponentActivity() {

    private val localFallbackController = object : InputController {
        override fun commitText(text: String) = Unit
        override fun setComposingText(text: String) = Unit
        override fun finishComposingText() = Unit
        override fun deleteBackward(count: Int) = Unit
        override fun deleteLastWord() = Unit
        override fun clearCurrentLine() = Unit
        override fun performEnterOrAction() = Unit
        override fun moveCursor(dxSteps: Int, dySteps: Int, extendSelection: Boolean) = Unit
        override fun performContextAction(action: EditContextAction) = Unit
        override fun getSelectedOrSurroundingText(): String = ""
        override fun requestScanDocument() = Unit
        override fun requestPickPhotoForOcr() = Unit
        override fun requestAudioPermission() = Unit
        override fun hasAudioPermission(): Boolean = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsRepo = remember { SettingsRepository(this) }
            val router = remember { RemoteInputRouter.getInstance(this) }
            val settings by settingsRepo.settingsFlow.collectAsState(initial = KeyboardSettings())
            val telemetry by router.telemetryEvent.collectAsState()
            val darkTheme = when (settings.themeMode) {
                KeyboardThemeMode.DARK -> true
                KeyboardThemeMode.LIGHT -> false
                KeyboardThemeMode.AUTO -> isSystemInDarkTheme()
            }

            KeyScribeTheme(
                darkTheme = darkTheme,
                themePreset = settings.themePreset,
                customTheme = settings.customTheme,
            ) {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .navigationBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                IconButton(
                                    onClick = { finish() },
                                    modifier = Modifier.testTag("remote_console_back_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.Gamepad,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.remote_console_title),
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = telemetry,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            TrackpadPanel(
                                controller = localFallbackController,
                                settings = settings,
                                isFullConsole = true,
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, RemoteConsoleActivity::class.java).apply {
                if (context !is ComponentActivity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }
    }
}
