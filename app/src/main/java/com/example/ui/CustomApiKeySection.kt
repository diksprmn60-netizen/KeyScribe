package com.example.ui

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
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

/**
 * Optional BYOK (Bring Your Own Key) Settings card allowing users to enter their own
 * Gemini API key instead of using built-in Firebase AI.
 *
 * Gated behind Google account verification (via Firebase Auth + Credential Manager) so
 * only a verified Google user can unlock, save, and use their own Gemini API key.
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

    LaunchedEffect(context, verifiedAccount?.uid) {
        UserApiKeyStore.syncForUser(context, verifiedAccount?.uid)
    }

    LaunchedEffect(Unit) {
        if (verifiedAccount == null) {
            GoogleAccountAuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { authError = null },
                onUnauthenticated = {},
            )
        }
    }

    val savedKey by UserApiKeyStore.apiKeyFlow.collectAsState()
    var keyDraft by remember(savedKey, verifiedAccount?.uid) { mutableStateOf(savedKey.orEmpty()) }
    var isKeyVisible by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    val restClient = remember { DirectGeminiRestClient() }

    SectionCard(title = "Custom Gemini API Key (Optional)", icon = Icons.Filled.Key) {
        // Active routing status badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Active AI source",
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            val usingCustom = verifiedAccount != null && !savedKey.isNullOrBlank()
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
                    text = if (usingCustom) "Custom API Key" else "Built-in Firebase AI",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (usingCustom) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
            }
        }

        val account = verifiedAccount
        if (account == null) {
            // Google Account verification gate before unlocking custom Gemini API key
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant.copy(alpha = 0.55f))
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                    .padding(14.dp)
                    .testTag("google_account_gate_card"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Google verification required",
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Verify Google Account to Unlock",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "Sign in with Google via Firebase Auth to verify your account before storing and using your own Gemini API key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                Button(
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
                            modifier = Modifier.size(18.dp),
                            color = colors.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Verifying Google Account...", fontSize = 13.sp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Sign in with Google", fontSize = 13.sp)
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
            // Verified Google account banner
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
                            text = account.displayName?.takeIf { it.isNotBlank() } ?: "Google Account Verified",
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
                        contentDescription = "Sign out of Google",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Sign out", fontSize = 12.sp)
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
                        text = "Security Disclaimer: Risk of Key Leaking",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSecondaryContainer,
                    )
                    Text(
                        text = "Any API key pasted on a device can leak through screenshots, screen sharing, shoulder surfing, clipboard history, or a compromised device. Restrict your key and set a spending limit in Google AI Studio, and never share screenshots while the key is visible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSecondaryContainer,
                    )
                    Text(
                        text = "Safeguards: saved encrypted per verified Google account on this device only, sent in HTTP headers (not URLs), never logged, and excluded from JSON backups.",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = colors.onSecondaryContainer.copy(alpha = 0.85f),
                    )
                }
            }

            // Plain-view key input so pasted characters stay visible immediately
            OutlinedTextField(
                value = keyDraft,
                onValueChange = {
                    keyDraft = it
                    statusMessage = null
                },
                label = { Text("Paste Gemini API key (AIza...)") },
                placeholder = { Text("Leave empty to use built-in Firebase AI") },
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

            // Action row: Paste (keeps visible), Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isEmpty()) {
                            statusMessage = "Clipboard is empty."
                            isErrorStatus = true
                        } else {
                            keyDraft = pasted
                            isKeyVisible = true
                            statusMessage = "Pasted — verify it above, then tap Save."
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
                    Text("Paste", fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        UserApiKeyStore.saveKey(context, keyDraft)
                            .onSuccess {
                                statusMessage = "Saved locally (encrypted) for ${account.email ?: "verified account"}."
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
                    Text("Save Key", fontSize = 12.sp)
                }
            }

            // Secondary actions when a key is entered or saved: Test + Clear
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
                    Text(if (isTesting) "Testing..." else "Test Key", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        UserApiKeyStore.clearKey(context)
                        keyDraft = ""
                        statusMessage = "Key cleared. Switched back to built-in Firebase AI."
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
                    Text("Clear", fontSize = 12.sp)
                }
            }

            AnimatedVisibility(visible = statusMessage != null) {
                Text(
                    text = statusMessage.orEmpty(),
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = if (isErrorStatus) colors.error else colors.tertiary,
                )
            }

            // Helpful 1-tap reminder when a custom key is saved while Online AI is still toggled off
            if (!savedKey.isNullOrBlank() && !settings.onlineAiEnabled) {
                OutlinedButton(
                    onClick = { scope.launch { settingsRepository.setOnlineAiEnabled(true) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("api_key_enable_online_ai"),
                ) {
                    Text("Turn On Online AI to Start Using Key", fontSize = 12.sp)
                }
            }
        }
    }
}
