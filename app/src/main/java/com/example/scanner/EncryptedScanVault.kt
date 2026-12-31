package com.example.scanner

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted vault for sensitive scans.
 * File layout: [1 byte IV length][IV bytes][AES-GCM ciphertext + 128-bit tag].
 */
object EncryptedScanVault {
    private const val DIR_NAME = "encrypted_scans"
    private const val KEY_ALIAS = "keyscribe_encrypted_scan_vault_v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    fun vaultDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    suspend fun saveEncryptedCopy(
        context: Context,
        sourceFile: File,
        displayName: String,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safe = SmartNamingHelper.sanitizeFileBase(displayName.substringBeforeLast('.'))
            val dest = File(vaultDir(context), "${safe}_${System.currentTimeMillis()}.enc")
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val plain = sourceFile.readBytes()
            val ciphertext = cipher.doFinal(plain)
            FileOutputStream(dest).use { fos ->
                fos.write(iv.size)
                fos.write(iv)
                fos.write(ciphertext)
            }
            dest
        }
    }

    suspend fun decryptToTempFile(
        context: Context,
        encryptedFile: File,
        targetFileName: String,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = encryptedFile.readBytes()
            require(raw.size > 13) { "Corrupted encrypted scan file." }
            val ivLen = raw[0].toInt() and 0xFF
            require(raw.size > 1 + ivLen) { "Invalid IV header." }
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val ciphertext = raw.copyOfRange(1 + ivLen, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(ciphertext)
            val tempDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
            val out = File(tempDir, targetFileName)
            out.writeBytes(plain)
            out
        }
    }

    fun listEncryptedCount(context: Context): Int =
        vaultDir(context).listFiles()?.count { it.isFile && it.extension == "enc" } ?: 0

    private fun getOrCreateKey(): SecretKey {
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
