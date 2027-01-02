package com.example.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local-only store for an optional user-entered Gemini API key (BYOK), gated by a
 * verified Google account UID from Firebase Auth.
 *
 * Keys are encrypted with an Android Keystore AES-256-GCM hardware-backed key before
 * writing to private SharedPreferences scoped by the verified Google user's UID.
 * They are never logged, never placed in URL query strings, and never included in JSON backups.
 */
object UserApiKeyStore {
    private const val PREFS_NAME = "keyscribe_secure_prefs"
    private const val KEY_ALIAS = "keyscribe_user_gemini_key_v1"
    private const val PREF_CIPHERTEXT_PREFIX = "gemini_api_key_ct_"
    private const val PREF_IV_PREFIX = "gemini_api_key_iv_"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    internal const val LOCAL_DEVICE_SLOT = "__local_device__"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var hasSyncedOnce: Boolean = false

    @Volatile
    private var lastSyncedSlot: String = LOCAL_DEVICE_SLOT

    private val _apiKeyFlow = MutableStateFlow<String?>(null)
    val apiKeyFlow: StateFlow<String?> = _apiKeyFlow.asStateFlow()

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        val slot = activeSlot(GoogleAccountAuthManager.currentUid())
        if (appContext === ctx && hasSyncedOnce && lastSyncedSlot == slot) return
        syncForUser(ctx, GoogleAccountAuthManager.currentUid())
    }

    fun syncForUser(context: Context, uid: String?) {
        val ctx = context.applicationContext
        appContext = ctx
        val cleanUid = uid?.takeIf { it.isNotBlank() }
        val slot = activeSlot(cleanUid)
        lastSyncedSlot = slot
        hasSyncedOnce = true
        val scopedKey = readDecryptedKey(ctx, slot)
        _apiKeyFlow.value = scopedKey ?: if (cleanUid != null) {
            readDecryptedKey(ctx, LOCAL_DEVICE_SLOT)
        } else {
            null
        }
    }

    fun currentKey(): String? = _apiKeyFlow.value?.takeIf { it.isNotBlank() }

    fun hasCustomKey(): Boolean = currentKey() != null

    /**
     * Validates user-entered API key formatting without leaking the key in error text.
     * Returns a short user-facing error message, or `null` when valid.
     */
    fun validateKeyFormat(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "Paste a Gemini API key first."
        if (trimmed.any { it.isWhitespace() }) return "API key cannot contain spaces or line breaks."
        if (trimmed.length < 16) return "API key looks too short. Double-check the full pasted key."
        return null
    }

    /**
     * Returns a masked summary (e.g. `AIza••••••Nic`) suitable for compact labels.
     */
    fun maskKey(key: String): String {
        val clean = key.trim()
        if (clean.length <= 8) return "••••••••"
        return "${clean.take(4)}••••••${clean.takeLast(4)}"
    }

    /**
     * Saves the Gemini API key encrypted with Android Keystore AES-256-GCM.
     * Uses the verified Google account UID slot when signed in, or the local
     * device-scoped slot when signed out so users are never blocked by Auth failures.
     */
    fun saveKey(context: Context, raw: String): Result<Unit> {
        val uid = GoogleAccountAuthManager.currentUid()?.takeIf { it.isNotBlank() }
        return saveKeyForUser(context, raw, uid ?: LOCAL_DEVICE_SLOT)
    }

    internal fun saveKeyForUser(context: Context, raw: String, uid: String): Result<Unit> {
        if (uid.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Storage slot identifier cannot be blank.")
            )
        }
        val validationError = validateKeyFormat(raw)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val clean = raw.trim()
        val ctx = context.applicationContext
        appContext = ctx
        return runCatching {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val encrypted = cipher.doFinal(clean.toByteArray(StandardCharsets.UTF_8))
            val iv = cipher.iv
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("$PREF_CIPHERTEXT_PREFIX$uid", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("$PREF_IV_PREFIX$uid", Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            lastSyncedSlot = uid
            hasSyncedOnce = true
            _apiKeyFlow.value = clean
        }
    }

    fun clearKey(context: Context? = appContext) {
        val uid = GoogleAccountAuthManager.currentUid()?.takeIf { it.isNotBlank() }
        clearKeyForUser(context, uid)
        clearKeyForUser(context, LOCAL_DEVICE_SLOT)
    }

    internal fun clearKeyForUser(context: Context? = appContext, uid: String?) {
        val ctx = context?.applicationContext ?: appContext
        if (!uid.isNullOrBlank()) {
            ctx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.remove("$PREF_CIPHERTEXT_PREFIX$uid")
                ?.remove("$PREF_IV_PREFIX$uid")
                ?.apply()
        }
        _apiKeyFlow.value = null
    }

    private fun activeSlot(uid: String?): String =
        uid?.takeIf { it.isNotBlank() } ?: LOCAL_DEVICE_SLOT

    private fun readDecryptedKey(context: Context, uid: String): String? = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ctB64 = prefs.getString("$PREF_CIPHERTEXT_PREFIX$uid", null) ?: return null
        val ivB64 = prefs.getString("$PREF_IV_PREFIX$uid", null) ?: return null
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_BITS, Base64.decode(ivB64, Base64.NO_WRAP))
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
        val plainBytes = cipher.doFinal(Base64.decode(ctB64, Base64.NO_WRAP))
        String(plainBytes, StandardCharsets.UTF_8).trim().takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }
}
