package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AUTO_CHECK_INTERVAL_MS
import com.example.data.AppUpdateInstallState
import com.example.data.AppUpdateManager
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.KeyScribeDatabase
import com.example.data.KeyboardSettings
import com.example.data.KeyboardThemeMode
import com.example.data.SettingsRepository
import com.example.data.UpdateCenterRepository
import com.example.data.configureAppCheck
import com.example.expression.ExpressionPackRepository
import com.example.ime.FloatingOverlayService
import com.example.ime.KeyboardMode
import com.example.ime.TrampolineActivity
import com.example.scanner.ScanMode
import com.example.scanner.SmartScannerActivity
import com.example.text.TextPredictionEngine
import com.example.text.TextShortcutsRepository
import com.example.ui.AppUpdateBannerCard
import com.example.ui.GuideScreen
import com.example.ui.HistoryScreen
import com.example.ui.MathAndScanStudioScreen
import com.example.ui.PlaygroundScreen
import com.example.ui.SettingsScreen
import com.example.ui.isKeyScribeEnabled
import com.example.ui.isKeyScribeSelected
import com.example.ui.showSystemImePicker
import com.example.ui.theme.KeyScribeTheme
import kotlinx.coroutines.launch
import java.io.File

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    PLAYGROUND(R.string.nav_playground, Icons.Filled.Keyboard, Icons.Outlined.Keyboard),
    STUDIO(R.string.nav_studio, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    HISTORY(R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
    GUIDE(R.string.nav_guide, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {
    private var requestedStartTab by mutableStateOf<String?>(null)
    private var requestedOpenUpdate by mutableStateOf(false)
    private var requestedOpenLayoutStudio by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedStartTab = intent.getStringExtra("extra_start_tab")
        requestedOpenUpdate = intent.getBooleanExtra("extra_open_update", false)
        requestedOpenLayoutStudio = intent.getBooleanExtra("extra_open_layout_studio", false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedStartTab = intent?.getStringExtra("extra_start_tab")
        requestedOpenUpdate = intent?.getBooleanExtra("extra_open_update", false) == true
        requestedOpenLayoutStudio = intent?.getBooleanExtra("extra_open_layout_studio", false) == true

        // STEP 1: Configure Firebase App Check with launch intent before UI or Firebase calls.
        configureAppCheck(this, intent)

        // STEP 2: Edge-to-edge display and Compose UI
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val db = remember { KeyScribeDatabase.getInstance(context) }
            val settingsRepository = remember { SettingsRepository(context) }
            val historyRepository = remember { HistoryRepository(db.historyDao()) }
            val clipboardVault = remember { ClipboardVaultRepository(context, db.clipboardDao()) }
            val expressionRepository = remember {
                ExpressionPackRepository(context, db.expressionPackDao(), db.recentExpressionDao())
            }
            val shortcutsRepository = remember { TextShortcutsRepository(context) }
            val predictionEngine = remember { TextPredictionEngine(context) }
            val updateCenter = remember {
                UpdateCenterRepository(context, db.toolVersionDao(), settingsRepository)
            }
            val settings by settingsRepository.settingsFlow.collectAsState(initial = KeyboardSettings())
            val darkTheme = when (settings.themeMode) {
                KeyboardThemeMode.DARK -> true
                KeyboardThemeMode.LIGHT -> false
                KeyboardThemeMode.AUTO -> isSystemInDarkTheme()
            }

            // Sweep orphaned vault files, seed starter expression packs on launch, and sync BYOK key store
            LaunchedEffect(Unit) {
                com.example.ai.UserApiKeyStore.initialize(context)
                clipboardVault.sweepOrphansAndStaleCaptures()
                expressionRepository.ensureStarterPacksSeeded()
            }
            LaunchedEffect(context) {
                com.example.ai.GoogleAccountAuthManager.observeAccount().collect { account ->
                    com.example.ai.UserApiKeyStore.syncForUser(context, account?.uid)
                }
            }

            // Automatic update & version registry check ONLY after DataStore emits real settings
            LaunchedEffect(settings.isLoaded, settings.autoCheckUpdates) {
                if (!settings.isLoaded) return@LaunchedEffect
                val isStale = System.currentTimeMillis() - settings.lastUpdateCheckMs > AUTO_CHECK_INTERVAL_MS
                if (settings.autoCheckUpdates && isStale) {
                    updateCenter.checkAllUpdates(
                        onlineAiEnabled = settings.onlineAiEnabled,
                        customFeedUrl = settings.updateFeedUrl,
                        handwritingLang = settings.handwritingLanguageTag,
                    )
                }
            }

            com.example.data.ProvideAppLanguage(
                language = settings.appLanguage,
                syncSystemLocale = true,
            ) {
                KeyScribeTheme(
                    darkTheme = darkTheme,
                    themePreset = settings.themePreset,
                    customTheme = settings.customTheme,
                ) {
                    KeyScribeAppShell(
                        settings = settings,
                        settingsRepository = settingsRepository,
                        historyRepository = historyRepository,
                        clipboardVault = clipboardVault,
                        expressionRepository = expressionRepository,
                        shortcutsRepository = shortcutsRepository,
                        predictionEngine = predictionEngine,
                        updateCenter = updateCenter,
                        requestedStartTab = requestedStartTab,
                        onClearRequestedStartTab = { requestedStartTab = null },
                        requestedOpenUpdate = requestedOpenUpdate,
                        onClearRequestedOpenUpdate = { requestedOpenUpdate = false },
                        requestedOpenLayoutStudio = requestedOpenLayoutStudio,
                        onClearRequestedOpenLayoutStudio = { requestedOpenLayoutStudio = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyScribeAppShell(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    expressionRepository: ExpressionPackRepository,
    shortcutsRepository: TextShortcutsRepository,
    predictionEngine: TextPredictionEngine,
    updateCenter: UpdateCenterRepository,
    requestedStartTab: String? = null,
    onClearRequestedStartTab: () -> Unit = {},
    requestedOpenUpdate: Boolean = false,
    onClearRequestedOpenUpdate: () -> Unit = {},
    requestedOpenLayoutStudio: Boolean = false,
    onClearRequestedOpenLayoutStudio: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(AppTab.PLAYGROUND) }
    var editorValue by remember { mutableStateOf(TextFieldValue("")) }
    var requestedKeyboardMode by remember { mutableStateOf<KeyboardMode?>(null) }
    var pendingRichPaste by remember { mutableStateOf<com.example.data.ClipboardItemEntity?>(null) }
    var incomingMathText by remember { mutableStateOf<String?>(null) }

    var imeEnabled by remember { mutableStateOf(isKeyScribeEnabled(context)) }
    var imeSelected by remember { mutableStateOf(isKeyScribeSelected(context)) }
    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMic = granted
    }

    LaunchedEffect(requestedStartTab) {
        if (!requestedStartTab.isNullOrBlank()) {
            AppTab.entries.find { it.name == requestedStartTab }?.let { currentTab = it }
            onClearRequestedStartTab()
        }
    }

    LaunchedEffect(requestedOpenLayoutStudio) {
        if (requestedOpenLayoutStudio) {
            currentTab = AppTab.SETTINGS
        }
    }

    LaunchedEffect(Unit) {
        ImeEventBus.consumePendingMathRequest()?.let { pending ->
            incomingMathText = pending.text
            currentTab = AppTab.STUDIO
        }
        ImeEventBus.events.collect { event ->
            when (event) {
                is ImeBridgeEvent.MathProcessTextRequested -> {
                    incomingMathText = event.text
                    currentTab = AppTab.STUDIO
                }
                is ImeBridgeEvent.RequestOpenTab -> {
                    AppTab.entries.find { it.name == event.tabName }?.let { currentTab = it }
                }
                else -> Unit
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                imeEnabled = isKeyScribeEnabled(context)
                imeSelected = isKeyScribeSelected(context)
                hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                val pendingInstall = AppUpdateManager.installState.value
                if (pendingInstall is AppUpdateInstallState.NeedsInstallPermission &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    context.packageManager.canRequestPackageInstalls()
                ) {
                    AppUpdateManager.triggerApkInstall(
                        context = context,
                        apkFile = File(pendingInstall.apkFilePath),
                        versionLabel = pendingInstall.versionLabel,
                    )
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = currentTab != AppTab.PLAYGROUND) {
        currentTab = AppTab.PLAYGROUND
    }

    val openImeSettings = {
        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
    }
    val openImePicker = {
        showSystemImePicker(context)
    }
    val requestSmartScan: (ScanMode) -> Unit = { mode ->
        SmartScannerActivity.start(context, mode)
    }
    val requestMlKitDocScan: (String, Int) -> Unit = { scriptPackName, pageLimit ->
        TrampolineActivity.startDocumentScanner(context, scriptPackName, pageLimit)
    }
    val requestScan = {
        TrampolineActivity.startDocumentScanner(context, settings.selectedOcrScript)
    }
    val requestCaptureScreen = {
        TrampolineActivity.start(context, TrampolineActivity.ACTION_CAPTURE_SCREEN)
    }
    val requestPickPhoto = {
        TrampolineActivity.start(context, TrampolineActivity.ACTION_PICK_PHOTO)
    }
    val requestAddClipboardImage = {
        TrampolineActivity.start(context, TrampolineActivity.ACTION_PICK_CLIPBOARD_IMAGE)
    }
    val requestAddClipboardFile = {
        TrampolineActivity.start(context, TrampolineActivity.ACTION_PICK_CLIPBOARD_FILE)
    }
    val toggleOverlay = {
        if (!Settings.canDrawOverlays(context)) {
            TrampolineActivity.start(context, TrampolineActivity.ACTION_REQUEST_OVERLAY)
        } else if (ImeEventBus.miniWindowState.value.isOverlayActive) {
            FloatingOverlayService.stop(context)
        } else {
            FloatingOverlayService.start(context)
        }
    }
    val sendToPlayground: (String) -> Unit = { snippet ->
        val nextText = if (editorValue.text.isEmpty()) snippet else "${editorValue.text}\n$snippet"
        editorValue = TextFieldValue(nextText, TextRange(nextText.length))
        currentTab = AppTab.PLAYGROUND
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 1200.dp)
                            .fillMaxWidth()
                            .fillMaxSize()
                            .align(Alignment.TopCenter),
                    ) {
                        if (currentTab != AppTab.GUIDE && currentTab != AppTab.SETTINGS) {
                            AppUpdateBannerCard(
                                compact = true,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (currentTab) {
                            AppTab.PLAYGROUND -> PlaygroundScreen(
                                settings = settings,
                                historyRepository = historyRepository,
                                clipboardVault = clipboardVault,
                                expressionRepository = expressionRepository,
                                shortcutsRepository = shortcutsRepository,
                                predictionEngine = predictionEngine,
                                editorValue = editorValue,
                                onEditorValueChange = { editorValue = it },
                                isImeEnabled = imeEnabled,
                                isImeSelected = imeSelected,
                                hasMicPermission = hasMic,
                                onOpenImeSettings = openImeSettings,
                                onShowImePicker = openImePicker,
                                onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onRequestScan = requestScan,
                                onRequestMlKitDocScan = requestMlKitDocScan,
                                onRequestSmartScan = requestSmartScan,
                                onRequestCaptureScreen = requestCaptureScreen,
                                onRequestPickPhoto = requestPickPhoto,
                                onRequestAddClipboardImage = requestAddClipboardImage,
                                onRequestAddClipboardFile = requestAddClipboardFile,
                                onToggleFloatingOverlay = toggleOverlay,
                                onSelectVoiceLanguage = { tag ->
                                    scope.launch { settingsRepository.setActiveVoiceLanguage(tag) }
                                },
                                onSelectHandwritingLanguage = { tag ->
                                    scope.launch {
                                        settingsRepository.setHandwritingLanguage(
                                            com.example.data.shortLanguageCode(tag)
                                        )
                                    }
                                },
                                onSelectOcrScript = { scriptName ->
                                    scope.launch { settingsRepository.setSelectedOcrScript(scriptName) }
                                },
                                onOpenSettingsTab = { currentTab = AppTab.SETTINGS },
                                onOpenLayoutStudio = {
                                    currentTab = AppTab.SETTINGS
                                    ImeEventBus.emit(ImeBridgeEvent.RequestOpenTab("SETTINGS"))
                                    context.startActivity(
                                        Intent(context, MainActivity::class.java).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                            putExtra("extra_start_tab", "SETTINGS")
                                            putExtra("extra_open_layout_studio", true)
                                        }
                                    )
                                },
                                requestedKeyboardMode = requestedKeyboardMode,
                                onClearRequestedMode = { requestedKeyboardMode = null },
                                pendingRichPaste = pendingRichPaste,
                                onClearPendingRichPaste = { pendingRichPaste = null },
                                editActions = run {
                                    val isLandNow = context.resources.configuration.orientation ==
                                        android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                    val curProfile = settings.let { s ->
                                        with(s) {
                                            if (isLandNow) com.example.data.OrientationLayoutProfile(
                                                keyHeightDp = landscapeKeyHeightDp,
                                                keyboardWidthPercent = landscapeKeyboardWidthPercent,
                                                toolbarHeightDp = landscapeToolbarHeightDp,
                                                toolbarIconSizeDp = landscapeToolbarIconSizeDp,
                                                predictionBarHeightDp = landscapePredictionBarHeightDp,
                                                keyGapDp = landscapeKeyGapDp,
                                                keyRowGapDp = landscapeKeyRowGapDp,
                                                keyCornerRadiusDp = landscapeKeyCornerRadiusDp,
                                                keyFontSizeSp = landscapeKeyFontSizeSp,
                                                keyIconSizeDp = landscapeKeyIconSizeDp,
                                                bottomRowScalePercent = landscapeBottomRowScalePercent,
                                                horizontalOffsetDp = landscapeHorizontalOffsetDp,
                                                verticalOffsetDp = landscapeVerticalOffsetDp,
                                                showNumberRow = landscapeShowNumberRow,
                                                stripOrder = landscapeStripOrder,
                                            ) else com.example.data.OrientationLayoutProfile(
                                                keyHeightDp = keyHeightDp,
                                                keyboardWidthPercent = keyboardWidthPercent,
                                                toolbarHeightDp = toolbarHeightDp,
                                                toolbarIconSizeDp = toolbarIconSizeDp,
                                                predictionBarHeightDp = predictionBarHeightDp,
                                                keyGapDp = keyGapDp,
                                                keyRowGapDp = keyRowGapDp,
                                                keyCornerRadiusDp = keyCornerRadiusDp,
                                                keyFontSizeSp = keyFontSizeSp,
                                                keyIconSizeDp = keyIconSizeDp,
                                                bottomRowScalePercent = bottomRowScalePercent,
                                                horizontalOffsetDp = keyboardHorizontalOffsetDp,
                                                verticalOffsetDp = keyboardVerticalOffsetDp,
                                                showNumberRow = showNumberRow,
                                                stripOrder = stripOrder,
                                            )
                                        }
                                    }
                                    fun updateProfile(transform: (com.example.data.OrientationLayoutProfile) -> com.example.data.OrientationLayoutProfile) {
                                        scope.launch {
                                            settingsRepository.saveOrientationProfile(isLandNow, transform(curProfile))
                                        }
                                    }
                                    com.example.ime.KeyboardLayoutEditActions(
                                        onUpdateStripOrder = { order -> updateProfile { it.copy(stripOrder = order) } },
                                        onUpdateKeyHeightDp = { value -> updateProfile { it.copy(keyHeightDp = value) } },
                                        onUpdateKeyboardWidthPercent = { value -> updateProfile { it.copy(keyboardWidthPercent = value) } },
                                        onUpdateToolbarHeightDp = { value -> updateProfile { it.copy(toolbarHeightDp = value) } },
                                        onUpdateToolbarIconSizeDp = { value -> updateProfile { it.copy(toolbarIconSizeDp = value) } },
                                        onUpdatePredictionBarHeightDp = { value -> updateProfile { it.copy(predictionBarHeightDp = value) } },
                                        onUpdateKeyIconSizeDp = { value -> updateProfile { it.copy(keyIconSizeDp = value) } },
                                        onUpdateBottomExtraGapDp = { value ->
                                            scope.launch { settingsRepository.setBottomExtraGapDp(value) }
                                        },
                                        onUpdateLandscapeBottomExtraGapDp = { value ->
                                            scope.launch { settingsRepository.setLandscapeBottomExtraGapDp(value) }
                                        },
                                        onUpdateHorizontalOffsetDp = { value -> updateProfile { it.copy(horizontalOffsetDp = value) } },
                                        onUpdateVerticalOffsetDp = { value -> updateProfile { it.copy(verticalOffsetDp = value) } },
                                        onResetLayout = {
                                            scope.launch { settingsRepository.resetOrientationLayout(isLandNow) }
                                        },
                                    )
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            AppTab.STUDIO -> MathAndScanStudioScreen(
                                historyRepository = historyRepository,
                                onlineAiEnabled = settings.onlineAiEnabled,
                                activeLanguages = settings.activeLanguages,
                                handwritingLanguageTag = settings.handwritingLanguageTag,
                                onSelectHandwritingLanguage = { tag ->
                                    scope.launch {
                                        settingsRepository.setHandwritingLanguage(
                                            com.example.data.shortLanguageCode(tag)
                                        )
                                    }
                                },
                                onEnableOnlineAi = {
                                    scope.launch { settingsRepository.setOnlineAiEnabled(true) }
                                },
                                onRequestDocumentScan = requestScan,
                                onRequestSmartScan = requestSmartScan,
                                onRequestCaptureScreen = requestCaptureScreen,
                                incomingMathText = incomingMathText,
                                onClearIncomingMathText = { incomingMathText = null },
                                onSendToPlayground = sendToPlayground,
                                modifier = Modifier.fillMaxSize(),
                            )
                            AppTab.HISTORY -> HistoryScreen(
                                historyRepository = historyRepository,
                                clipboardVault = clipboardVault,
                                expressionRepository = expressionRepository,
                                totalVaultLimitMb = settings.totalVaultLimitMb,
                                autoSaveDownloadsToFolders = settings.autoSaveDownloadsToFolders,
                                defaultNoteExportFormat = settings.defaultNoteExportFormat,
                                showClipboardNoteAction = settings.showClipboardNoteAction,
                                onRequestAddImage = requestAddClipboardImage,
                                onRequestAddFile = requestAddClipboardFile,
                                onSendToPlayground = sendToPlayground,
                                onPasteRichItemToPlayground = { item ->
                                    pendingRichPaste = item
                                    currentTab = AppTab.PLAYGROUND
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            AppTab.GUIDE -> GuideScreen(
                                isImeEnabled = imeEnabled,
                                isImeSelected = imeSelected,
                                onOpenImeSettings = openImeSettings,
                                onShowImePicker = openImePicker,
                                onOpenScanner = requestScan,
                                onOpenSettingsTab = { currentTab = AppTab.SETTINGS },
                                modifier = Modifier.fillMaxSize(),
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                settingsRepository = settingsRepository,
                                updateCenter = updateCenter,
                                historyRepository = historyRepository,
                                clipboardVault = clipboardVault,
                                expressionRepository = expressionRepository,
                                shortcutsRepository = shortcutsRepository,
                                isImeEnabled = imeEnabled,
                                isImeSelected = imeSelected,
                                hasMicPermission = hasMic,
                                onOpenImeSettings = openImeSettings,
                                onShowImePicker = openImePicker,
                                onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                openUpdatesDirectly = requestedOpenUpdate,
                                onClearOpenUpdatesDirectly = onClearRequestedOpenUpdate,
                                openLayoutStudioDirectly = requestedOpenLayoutStudio,
                                onClearOpenLayoutStudioDirectly = onClearRequestedOpenLayoutStudio,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}
