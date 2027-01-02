package com.example.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineTranslatorTest {

    @Test
    fun translatesCommonEnglishPhrasesToIndonesian() {
        val result = OfflineTranslator.translate(
            text = "Good morning, thank you very much!",
            direction = TranslateDirection.EN_TO_ID,
        )
        assertEquals("Selamat pagi, terima kasih banyak!", result.translatedText)
        assertEquals("en", result.detectedSource)
        assertEquals("id", result.targetLanguage)
        assertEquals(100, result.coveragePercent)
    }

    @Test
    fun translatesCommonIndonesianPhrasesToEnglish() {
        val result = OfflineTranslator.translate(
            text = "Selamat pagi, apa kabar?",
            direction = TranslateDirection.ID_TO_EN,
        )
        assertEquals("Good morning, how are you?", result.translatedText)
        assertEquals("id", result.detectedSource)
        assertEquals("en", result.targetLanguage)
    }

    @Test
    fun autoDetectsDirectionAndHandlesMultilineInput() {
        val idResult = OfflineTranslator.translate("Terima kasih banyak ya, sampai jumpa besok")
        assertEquals(TranslateDirection.ID_TO_EN, idResult.directionUsed)
        assertTrue(idResult.translatedText.startsWith("Thank you very much"))
        assertTrue(idResult.translatedText.contains("see you tomorrow"))

        val enResult = OfflineTranslator.translate("Please wait.\nSee you later")
        assertEquals(TranslateDirection.EN_TO_ID, enResult.directionUsed)
        assertEquals("Mohon tunggu.\nSampai jumpa nanti", enResult.translatedText)
    }

    @Test
    fun preservesAllCapsUnknownNamesAndBlankInputs() {
        val blank = OfflineTranslator.translate("   ")
        assertEquals("", blank.translatedText)
        assertEquals(0, blank.totalTokens)

        val caps = OfflineTranslator.translate("ON MY WAY", TranslateDirection.EN_TO_ID)
        assertEquals("SEDANG DI JALAN", caps.translatedText)

        val unknown = OfflineTranslator.translate("Hello KeyScribe 2026", TranslateDirection.EN_TO_ID)
        assertEquals("Halo KeyScribe 2026", unknown.translatedText)
        assertTrue(unknown.coveragePercent in 1..99)
    }
}
