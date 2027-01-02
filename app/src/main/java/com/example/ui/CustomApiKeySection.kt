package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.DirectGeminiRestClient
import com.example.ai.GoogleAccountAuthManager
import com.example.ai.UserApiKeyStore
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.data.appStr
import com.example.data.appStrFormat
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

/**
 * Optional BYOK (Bring Your Own Key) Settings card allowing users to enter, save, test,
 * and clear their own Gemini API key immediately using hardware-backed Android Keystore
 * AES-256-GCM storage — no Google Sign-In required.
 *
 * Google Sign-In via Firebase Auth remains available as an optional account card with
 * full error diagnostics and live APK signing SHA-1 display.
 */
@Composable
fun CustomApiKeySection(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val verifiedAccount by GoogleAccountAuthManager.observeAccount().collectAsStateWithLifecycle(
        initialValue = GoogleAccountAuthManager.currentAccount()
    )

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    val apkSha1 = remember(context) { GoogleAccountAuthManager.currentApkSha1(context) }

    LaunchedEffect(context, verifiedAccount?.uid) {
        UserApiKeyStore.syncForUser(context, verifiedAccount?.uid)
    }

    val savedKey by UserApiKeyStore.apiKeyFlow.collectAsState()
    var keyDraft by remember(savedKey, verifiedAccount?.uid) { mutableStateOf(savedKey.orEmpty()) }
    var isKeyVisible by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    val restClient = remember { DirectGeminiRestClient() }

    val savedLocalMsg = appStr("byok_saved_local", "Saved locally (encrypted on this device).")
    val clearedMsg = appStr("byok_cleared_msg", "Key cleared. Switched back to built-in Firebase AI.")
    val clipboardEmptyMsg = appStr("byok_clipboard_empty", "Clipboard is empty.")
    val pastedMsg = appStr("byok_pasted_msg", "Pasted — verify it above, then tap Save.")
    val sha1CopiedMsg = appStr("byok_sha1_copied", "Copied APK SHA-1 fingerprint")
    val savedAccountTemplate = appStr("byok_saved_account", "Saved encrypted for %1\$s.")

    SectionCard(
        title = appStr("byok_section_title", "Custom Gemini API Key (Optional)"),
        icon = Icons.Filled.Key,
    ) {
        // Active routing status badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = appStr("byok_active_source_label", "Active AI source"),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            val usingCustom = !savedKey.isNullOrBlank()
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (usingCustom) colors.primaryContainer else colors.surfaceVariant)
                    .border(
                        1.dp,
                        if (usingCustom) colors.primary else colors.outlineVariant,
                        RoundedCornerShape(999.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("api_key_source_badge"),
            ) {
                Text(
                    text = if (usingCustom) {
                        appStr("byok_source_custom", "Custom API Key")
                    } else {
                        appStr("byok_source_firebase", "Built-in Firebase AI")
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (usingCustom) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
            }
        }

        // Always-available local encrypted storage banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primaryContainer.copy(alpha = 0.35f))
                .border(1.dp, colors.primary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(10.dp)
                .testTag("api_key_local_storage_badge"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = appStr("byok_local_mode_title", "Local Encrypted Storage (No Sign-In Needed)"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
                Text(
                    text = appStr(
                        "byok_local_mode_desc",
                        "Save your Gemini API key directly in hardware-backed AES-256-GCM storage on this device. Google Sign-In is optional.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Prominent leak-risk disclaimer warning
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.secondaryContainer.copy(alpha = 0.65f))
                .border(1.dp, colors.secondary.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .padding(12.dp)
                .testTag("api_key_leak_disclaimer"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "Security warning",
                tint = colors.secondary,
                modifier = Modifier.size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = appStr("byok_leak_title", "Security Disclaimer: Risk of Key Leaking"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSecondaryContainer,
                )
                Text(
                    text = appStr(
                        "byok_leak_body",
                        "Any API key pasted on a device can leak through screenshots, screen sharing, shoulder surfing, clipboard history, or a compromised device. Restrict your key and set a spending limit in Google AI Studio, and never share screenshots while the key is visible.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSecondaryContainer,
                )
                Text(
                    text = appStr(
                        "byok_leak_safeguards",
                        "Safeguards: saved encrypted with Android Keystore on this device only, sent in HTTP headers (not URLs), never logged, and excluded from backups.",
                    ),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = colors.onSecondaryContainer.copy(alpha = 0.85f),
                )
            }
        }

        // Always-enabled API key input
        OutlinedTextField(
            value = keyDraft,
            onValueChange = {
                keyDraft = it
                statusMessage = null
            },
            label = { Text(appStr("byok_input_label", "Paste Gemini API key (AIza...)")) },
            placeholder = { Text(appStr("byok_input_placeholder", "Leave empty to use built-in Firebase AI")) },
            singleLine = false,
            maxLines = 3,
            visualTransformation = if (isKeyVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(
                    onClick = { isKeyVisible = !isKeyVisible },
                    modifier = Modifier.testTag("api_key_visibility_toggle"),
                ) {
                    Icon(
                        imageVector = if (isKeyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (isKeyVisible) "Hide API key" else "Show API key",
                    )
                }
            },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("api_key_input"),
        )

        // Action row: Paste + Save
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                    if (pasted.isEmpty()) {
                        statusMessage = clipboardEmptyMsg
                        isErrorStatus = true
                    } else {
                        keyDraft = pasted
                        isKeyVisible = true
                        statusMessage = pastedMsg
                        isErrorStatus = false
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("api_key_paste_button"),
            ) {
                Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(appStr("byok_paste_btn", "Paste"), fontSize = 12.sp)
            }
            Button(
                onClick = {
                    val accountEmail = verifiedAccount?.email
                    UserApiKeyStore.saveKey(context, keyDraft)
                        .onSuccess {
                            statusMessage = if (!accountEmail.isNullOrBlank()) {
                                String.format(savedAccountTemplate, accountEmail)
                            } else {
                                savedLocalMsg
                            }
                            isErrorStatus = false
                        }
                        .onFailure { err ->
                            statusMessage = err.message ?: "Could not save API key."
                            isErrorStatus = true
                        }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("api_key_save_button"),
            ) {
                Text(appStr("byok_save_btn", "Save Key"), fontSize = 12.sp)
            }
        }

        // Secondary actions: Test + Clear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val target = keyDraft.trim().ifBlank { savedKey.orEmpty() }
                    isTesting = true
                    statusMessage = null
                    scope.launch {
                        restClient.testApiKey(target)
                            .onSuccess { ok ->
                                statusMessage = ok
                                isErrorStatus = false
                            }
                            .onFailure { err ->
                                statusMessage = err.message ?: "Connection failed."
                                isErrorStatus = true
                            }
                        isTesting = false
                    }
                },
                enabled = !isTesting && (keyDraft.isNotBlank() || !savedKey.isNullOrBlank()),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("api_key_test_button"),
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    if (isTesting) appStr("byok_testing", "Testing...") else appStr("byok_test_btn", "Test Key"),
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(
                onClick = {
                    UserApiKeyStore.clearKey(context)
                    keyDraft = ""
                    statusMessage = clearedMsg
                    isErrorStatus = false
                },
                enabled = keyDraft.isNotBlank() || !savedKey.isNullOrBlank(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("api_key_clear_button"),
            ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(appStr("byok_clear_btn", "Clear"), fontSize = 12.sp)
            }
        }

        AnimatedVisibility(visible = statusMessage != null) {
            Text(
                text = statusMessage.orEmpty(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = if (isErrorStatus) colors.error else colors.tertiary,
                modifier = Modifier.testTag("api_key_status_message"),
            )
        }

        if (!savedKey.isNullOrBlank() && !settings.onlineAiEnabled) {
            OutlinedButton(
                onClick = { scope.launch { settingsRepository.setOnlineAiEnabled(true) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("api_key_enable_online_ai"),
            ) {
                Text(appStr("byok_enable_online_ai", "Turn On Online AI to Start Using Key"), fontSize = 12.sp)
            }
        }

        HorizontalDivider(color = colors.outlineVariant)

        // Optional Google Account (Firebase Auth) & SHA-1 diagnostics card
        val account = verifiedAccount
        if (account == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant.copy(alpha = 0.5f))
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("google_account_gate_card"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = appStr("byok_optional_google_title", "Optional Google Account (Firebase)"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = appStr(
                                "byok_optional_google_desc",
                                "Sign in to link your key to your Google account. On debug APKs, Google Sign-In requires registering the APK SHA-1 in Firebase Console.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        isSigningIn = true
                        authError = null
                        GoogleAccountAuthManager.onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onAuthSuccess = {
                                isSigningIn = false
                                authError = null
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                authError = msg
                            },
                            onAuthCancelled = {
                                isSigningIn = false
                            },
                        )
                    },
                    enabled = !isSigningIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("google_sign_in_button"),
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(appStr("byok_signing_in", "Verifying Google Account..."), fontSize = 12.sp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(appStr("byok_sign_in_btn", "Sign in with Google"), fontSize = 12.sp)
                    }
                }

                if (!apkSha1.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surface)
                            .border(0.75.dp, colors.outlineVariant, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appStr("byok_sha1_label", "APK Signing SHA-1"),
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = apkSha1,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("APK SHA-1", apkSha1))
                                statusMessage = sha1CopiedMsg
                                isErrorStatus = false
                            },
                            modifier = Modifier.testTag("copy_apk_sha1_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = appStr("byok_sha1_copy_btn", "Copy SHA-1"),
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = authError != null) {
                    Text(
                        text = authError.orEmpty(),
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = colors.error,
                        modifier = Modifier.testTag("google_sign_in_error"),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.tertiaryContainer.copy(alpha = 0.45f))
                    .border(1.dp, colors.tertiary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("google_verified_banner"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = "Verified Google account",
                        tint = colors.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = account.displayName?.takeIf { it.isNotBlank() }
                                ?: appStr("byok_verified_title", "Google Account Verified"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = account.email ?: account.uid,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                TextButton(
                    onClick = {
                        statusMessage = null
                        authError = null
                        GoogleAccountAuthManager.signOut(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("google_sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = appStr("byok_sign_out_btn", "Sign out"),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(appStr("byok_sign_out_btn", "Sign out"), fontSize = 12.sp)
                }
            }
        }
    }
}
