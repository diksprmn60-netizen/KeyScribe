package com.example.ai

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

data class VerifiedGoogleAccount(
    val uid: String,
    val email: String?,
    val displayName: String?,
)

fun FirebaseUser.toVerifiedGoogleAccount(): VerifiedGoogleAccount = VerifiedGoogleAccount(
    uid = uid,
    email = email,
    displayName = displayName,
)

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Manages Google account verification using Firebase Auth + Jetpack Credential Manager.
 * Used exclusively to verify a user's Google account before unlocking BYOK Gemini API key storage.
 */
object GoogleAccountAuthManager {

    fun currentAccount(): VerifiedGoogleAccount? = runCatching {
        Firebase.auth.currentUser?.toVerifiedGoogleAccount()
    }.getOrNull()

    fun currentUid(): String? = runCatching {
        Firebase.auth.currentUser?.uid
    }.getOrNull()

    fun observeAccount(): Flow<VerifiedGoogleAccount?> {
        val auth = runCatching { Firebase.auth }.getOrNull() ?: return flowOf(null)
        return callbackFlow {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                trySend(firebaseAuth.currentUser?.toVerifiedGoogleAccount())
            }
            auth.addAuthStateListener(listener)
            awaitClose { auth.removeAuthStateListener(listener) }
        }
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (VerifiedGoogleAccount) -> Unit,
        onUnauthenticated: () -> Unit,
    ) {
        val existing = currentAccount()
        if (existing != null) {
            onAuthSuccess(existing)
            return
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return
        }
        val clientId = resolveDefaultWebClientId(context) ?: run {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val user = result.user?.toVerifiedGoogleAccount()
                    if (user != null) {
                        UserApiKeyStore.syncForUser(context, user.uid)
                        onAuthSuccess(user)
                    } else {
                        onUnauthenticated()
                    }
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (VerifiedGoogleAccount) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit = {},
    ) {
        val activity = context.findActivity() ?: run {
            onAuthError("Unable to launch Google Sign-In without an Activity context.")
            return
        }
        val clientId = resolveDefaultWebClientId(context) ?: run {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val user = result.user?.toVerifiedGoogleAccount()
                    if (user != null) {
                        UserApiKeyStore.syncForUser(context, user.uid)
                        onAuthSuccess(user)
                    } else {
                        onAuthError("Google sign-in succeeded but no user profile was returned.")
                    }
                } else {
                    onAuthError("Unexpected credential type returned by Google Sign-In.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onAuthError(formatAuthFailureMessage(context, e))
            }
        }
    }

    fun signOut(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {},
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    runCatching { Firebase.auth.signOut() }
                    UserApiKeyStore.syncForUser(context, null)
                    onSignOutComplete()
                }
            }
        }
    }

    /**
     * Reads the currently installed APK's signing certificate SHA-1 fingerprint so users
     * can register debug/release builds in Firebase Console when Google Sign-In rejects a key.
     */
    @Suppress("DEPRECATION")
    fun currentApkSha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val signatureBytes: ByteArray? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val sig = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners.firstOrNull()
            } else {
                signingInfo?.signingCertificateHistory?.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            val info = pm.getPackageInfo(pkgName, android.content.pm.PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        }
        signatureBytes?.let { bytes ->
            val digest = java.security.MessageDigest.getInstance("SHA-1").digest(bytes)
            digest.joinToString(":") { b -> "%02X".format(b) }
        }
    }.getOrNull()

    internal fun formatAuthFailureMessage(context: Context, error: Throwable): String {
        val rawMsg = error.localizedMessage.orEmpty().ifBlank { error.javaClass.simpleName }
        val firebaseCode = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
        val combined = listOfNotNull(firebaseCode, rawMsg).joinToString(" · ")
        val looksLikeShaMismatch = rawMsg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            rawMsg.contains("10:", ignoreCase = false) ||
            rawMsg.contains("ApiException", ignoreCase = true) ||
            rawMsg.contains("misconfigured", ignoreCase = true) ||
            firebaseCode in setOf("ERROR_INVALID_CREDENTIAL", "ERROR_OPERATION_NOT_ALLOWED")
        val sha1 = if (looksLikeShaMismatch) currentApkSha1(context) else null
        return buildString {
            append(combined)
            if (looksLikeShaMismatch) {
                append("\nLikely cause: APK signing SHA-1 is not registered in Firebase Console or Google provider is disabled.")
                if (!sha1.isNullOrBlank()) {
                    append("\nAPK SHA-1: $sha1")
                }
                append("\nTip: You can still save your Gemini API key locally above without signing in.")
            }
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun resolveDefaultWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName,
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId).trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
    }
}
