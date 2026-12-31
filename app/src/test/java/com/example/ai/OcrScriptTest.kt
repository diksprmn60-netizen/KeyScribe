package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class OcrScriptTest {
    @Test
    fun storageTagResolvesKnownScript() {
        assertEquals(OcrScript.JAPANESE, OcrScript.fromStorageTag("JAPANESE"))
        assertEquals(OcrScript.CHINESE, OcrScript.fromStorageTag("chinese"))
    }

    @Test
    fun unknownStorageTagFallsBackToLatin() {
        assertEquals(OcrScript.LATIN, OcrScript.fromStorageTag("not-a-script"))
    }

    @Test
    fun catalogContainsOnlySupportedRecognizerScripts() {
        assertEquals(
            setOf("LATIN", "CHINESE", "DEVANAGARI", "JAPANESE", "KOREAN"),
            OcrScript.entries.map { it.name }.toSet(),
        )
    }
}
