package com.example.data

import com.example.text.AutoCorrectRule
import com.example.text.MacroCategories
import com.example.text.TextShortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VaultCryptoAndBackupTest {

    private fun testAesKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun storageEncryptionRoundTripsWithInjectedKey() {
        val key = testAesKey()
        val secret = "Meet at Jl. Sudirman No. 45 at 09:30"
        val encrypted = VaultCrypto.encryptForStorage(secret, keyOverride = key)

        assertTrue(VaultCrypto.isEncryptedForStorage(encrypted))
        assertFalse(encrypted.contains("Sudirman"))
        assertEquals(secret, VaultCrypto.decryptIfEncrypted(encrypted, keyOverride = key))
        // Re-encrypting an already encrypted value is a no-op.
        assertEquals(encrypted, VaultCrypto.encryptForStorage(encrypted, keyOverride = key))
    }

    @Test
    fun legacyPlaintextPassesThroughUntouched() {
        val legacy = "Plain clipboard note from v1.3.0"
        assertFalse(VaultCrypto.isEncryptedForStorage(legacy))
        assertEquals(legacy, VaultCrypto.decryptIfEncrypted(legacy))
    }

    @Test
    fun passphraseBackupRoundTripsAndRejectsWrongPassphrase() {
        val json = """{"app":"KeyScribe","backupFormatVersion":2,"shortcuts":[]}"""
        val tooShort = VaultCrypto.encryptBackupWithPassphrase(json, "123")
        assertTrue(tooShort.isFailure)

        val encrypted = VaultCrypto.encryptBackupWithPassphrase(json, "kunci-aman-99").getOrThrow()
        assertTrue(VaultCrypto.isEncryptedBackup(encrypted))
        assertFalse(encrypted.contains("KeyScribe"))

        val decrypted = VaultCrypto.decryptBackupWithPassphrase(encrypted, "kunci-aman-99").getOrThrow()
        assertEquals(json, decrypted)

        val wrong = VaultCrypto.decryptBackupWithPassphrase(encrypted, "wrong-pass")
        assertTrue(wrong.isFailure)
    }

    @Test
    fun backupJsonEncodesAndDecodesMacrosAndRules() {
        val shortcuts = listOf(
            TextShortcut(
                trigger = "/sig",
                expansion = "Best,\nDika\n{{date}}",
                enabled = true,
                category = MacroCategories.CONTACT,
                usageCount = 12,
                lastUsedAt = 123456L,
                appendSpace = false,
            ),
            TextShortcut(
                trigger = "omw",
                expansion = "On my way!",
                enabled = false,
                category = MacroCategories.REPLIES,
            ),
        )
        val rules = listOf(
            AutoCorrectRule(typo = "teh", replacement = "the", enabled = true),
            AutoCorrectRule(typo = "yg", replacement = "yang", enabled = false),
        )

        val json = KeyScribeBackupManager.encodeShortcutsBundleJson(
            shortcuts = shortcuts,
            autoCorrectRules = rules,
            appVersion = "1.4.0",
        )
        val parsed = KeyScribeBackupManager.parseBackupJson(json).getOrThrow()

        assertEquals(BackupPayload.BACKUP_FORMAT_VERSION, parsed.formatVersion)
        assertEquals(2, parsed.shortcuts.size)
        assertEquals("/sig", parsed.shortcuts[0].trigger)
        assertEquals(MacroCategories.CONTACT, parsed.shortcuts[0].category)
        assertEquals(12, parsed.shortcuts[0].usageCount)
        assertFalse(parsed.shortcuts[0].appendSpace)
        assertFalse(parsed.shortcuts[1].enabled)
        assertEquals(2, parsed.autoCorrectRules.size)
        assertEquals("the", parsed.autoCorrectRules[0].replacement)
        assertFalse(parsed.autoCorrectRules[1].enabled)
    }
}
