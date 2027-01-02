package com.example.ai

import com.example.data.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDictationSupportTest {

    @Test
    fun coreLanguagesAreIndonesianAndEnglishAndOthersAreDownloadable() {
        val core = VoiceLanguageCatalog.coreLanguages().map { it.tag }.toSet()
        assertEquals(setOf("en-US", "id-ID"), core)
        assertTrue(VoiceLanguageCatalog.isCoreLanguage("id-ID"))
        assertTrue(VoiceLanguageCatalog.isCoreLanguage("id_ID"))
        assertTrue(VoiceLanguageCatalog.isCoreLanguage("en-US"))
        assertFalse(VoiceLanguageCatalog.isCoreLanguage("ja-JP"))
        assertFalse(VoiceLanguageCatalog.isCoreLanguage("es-ES"))

        val downloadable = VoiceLanguageCatalog.downloadableLanguages()
        assertTrue(downloadable.isNotEmpty())
        assertTrue(downloadable.none { it.isCoreDefault })
        assertTrue(downloadable.any { it.tag == "ja-JP" })
        assertTrue(downloadable.any { it.tag == "es-ES" })
        assertTrue(downloadable.any { it.tag == "fr-FR" })
        assertTrue(downloadable.any { it.tag == "en-GB" })
    }

    @Test
    fun defaultSettingsEnableBothIndonesianAndEnglishVoice() {
        val defaults = KeyboardSettings()
        assertTrue("id-ID" in defaults.selectedVoiceLanguages)
        assertTrue("en-US" in defaults.selectedVoiceLanguages)
    }

    @Test
    fun parsesIndonesianAndEnglishVoiceCommands() {
        assertEquals(VoiceDictationEngine.VoiceCommand.NEW_LINE, VoiceDictationEngine.parseVoiceCommand("new line"))
        assertEquals(VoiceDictationEngine.VoiceCommand.NEW_LINE, VoiceDictationEngine.parseVoiceCommand("Baris baru."))
        assertEquals(VoiceDictationEngine.VoiceCommand.DELETE_LAST_WORD, VoiceDictationEngine.parseVoiceCommand("hapus kata"))
        assertEquals(VoiceDictationEngine.VoiceCommand.CLEAR_LINE, VoiceDictationEngine.parseVoiceCommand("bersihkan baris"))
        assertEquals(VoiceDictationEngine.VoiceCommand.PERIOD, VoiceDictationEngine.parseVoiceCommand("titik"))
        assertEquals(VoiceDictationEngine.VoiceCommand.COMMA, VoiceDictationEngine.parseVoiceCommand("koma"))
        assertEquals(VoiceDictationEngine.VoiceCommand.QUESTION_MARK, VoiceDictationEngine.parseVoiceCommand("tanda tanya?"))
        assertEquals(VoiceDictationEngine.VoiceCommand.SEND, VoiceDictationEngine.parseVoiceCommand("kirim!"))
        assertNull(VoiceDictationEngine.parseVoiceCommand("halo apa kabar hari ini"))
        assertNull(VoiceDictationEngine.parseVoiceCommand("hello how are you"))
    }
}
