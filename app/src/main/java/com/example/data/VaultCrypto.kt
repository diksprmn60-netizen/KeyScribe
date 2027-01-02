package com.example.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encryption utilities for KeyScribe's offline Vault & backups:
 * 1. Device-at-rest AES-256-GCM encryption via AndroidKeyStore (`ENCv1:` envelope),
 *    preserving full backwards compatibility with legacy plaintext Room rows.
 * 2. Portable passphrase-based AES-256-GCM + PBKDF2WithHmacSHA256 encryption (`KSB1:` envelope)
 *    for encrypted `.ksb` backup export/import.
 */
object VaultCrypto {
    private const val TAG = "VaultCrypto"
    const val ENC_PREFIX = "ENCv1:"
    const val BACKUP_PREFIX = "KSB1:"
    const val MIN_PASSPHRASE_LENGTH = 6

    private const val KEY_ALIAS = "keyscribe_text_vault_aes256_v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PBKDF2_SALT_BYTES = 16
    private const val AES_KEY_BITS = 256

    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedKey: SecretKey? = null

    fun isEncryptedForStorage(value: String): Boolean = value.startsWith(ENC_PREFIX)

    fun isEncryptedBackup(payload: String): Boolean = payload.trimStart().startsWith(BACKUP_PREFIX)

    /**
     * Encrypts [plain] into an `ENCv1:` AES-256-GCM string.
     * Already-encrypted or blank inputs are returned unchanged.
     * If AndroidKeyStore is unavailable (e.g., headless test JVM without [keyOverride]),
     * returns [plain] rather than crashing or losing user data.
     */
    fun encryptForStorage(plain: String, keyOverride: SecretKey? = null): String {
        if (plain.isEmpty() || isEncryptedForStorage(plain)) return plain
        return try {
            val key = keyOverride ?: getOrCreateKey() ?: return plain
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val packed = ByteArray(1 + iv.size + ciphertext.size)
            packed[0] = iv.size.toByte()
            System.arraycopy(iv, 0, packed, 1, iv.size)
            System.arraycopy(ciphertext, 0, packed, 1 + iv.size, ciphertext.size)
            ENC_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.w(TAG, "Storage encryption unavailable; falling back to plaintext", e)
            plain
        }
    }

    /**
     * Decrypts an `ENCv1:` string back to UTF-8 plaintext.
     * Legacy plaintext rows without the `ENCv1:` prefix pass through untouched.
     */
    fun decryptIfEncrypted(raw: String, keyOverride: SecretKey? = null): String {
        if (raw.isEmpty() || !isEncryptedForStorage(raw)) return raw
        return try {
            val key = keyOverride ?: getOrCreateKey() ?: return ""
            val packed = Base64.decode(raw.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            if (packed.size <= 13) return ""
            val ivLen = packed[0].toInt() and 0xFF
            if (ivLen <= 0 || packed.size <= 1 + ivLen) return ""
            val iv = packed.copyOfRange(1, 1 + ivLen)
            val ciphertext = packed.copyOfRange(1 + ivLen, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decrypt vault text field", e)
            ""
        }
    }

    /**
     * Encrypts backup JSON with a user-supplied passphrase using PBKDF2WithHmacSHA256 + AES-256-GCM.
     * Output layout: `KSB1:<base64([16B salt][1B ivLen][iv][ciphertext+tag])>`.
     */
    fun encryptBackupWithPassphrase(plainJson: String, passphrase: String): Result<String> = runCatching {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
        }
        val salt = ByteArray(PBKDF2_SALT_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(GCM_IV_BYTES).also(secureRandom::nextBytes)
        val key = derivePassphraseKey(passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val packed = ByteArray(PBKDF2_SALT_BYTES + 1 + iv.size + ciphertext.size)
        System.arraycopy(salt, 0, packed, 0, PBKDF2_SALT_BYTES)
        packed[PBKDF2_SALT_BYTES] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, PBKDF2_SALT_BYTES + 1, iv.size)
        System.arraycopy(ciphertext, 0, packed, PBKDF2_SALT_BYTES + 1 + iv.size, ciphertext.size)
        BACKUP_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    /**
     * Decrypts a `KSB1:` passphrase-encrypted backup payload back to UTF-8 JSON.
     */
    fun decryptBackupWithPassphrase(payload: String, passphrase: String): Result<String> = runCatching {
        val clean = payload.trim()
        require(clean.startsWith(BACKUP_PREFIX)) { "Invalid encrypted backup header." }
        require(passphrase.isNotEmpty()) { "Passphrase is required." }
        val packed = Base64.decode(clean.removePrefix(BACKUP_PREFIX), Base64.NO_WRAP)
        require(packed.size > PBKDF2_SALT_BYTES + 1 + GCM_IV_BYTES) { "Corrupted encrypted backup file." }
        val salt = packed.copyOfRange(0, PBKDF2_SALT_BYTES)
        val ivLen = packed[PBKDF2_SALT_BYTES].toInt() and 0xFF
        require(ivLen in 12..16 && packed.size > PBKDF2_SALT_BYTES + 1 + ivLen) { "Invalid backup IV header." }
        val ivStart = PBKDF2_SALT_BYTES + 1
        val iv = packed.copyOfRange(ivStart, ivStart + ivLen)
        val ciphertext = packed.copyOfRange(ivStart + ivLen, packed.size)
        val key = derivePassphraseKey(passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun derivePassphraseKey(passphrase: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, AES_KEY_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun getOrCreateKey(): SecretKey? {
        cachedKey?.let { return it }
        return synchronized(this) {
            cachedKey?.let { return@synchronized it }
            runCatching {
                val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) {
                    cachedKey = existing
                    return@runCatching existing
                }
                val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(AES_KEY_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()
                gen.init(spec)
                gen.generateKey().also { cachedKey = it }
            }.getOrNull()
        }
    }
}
