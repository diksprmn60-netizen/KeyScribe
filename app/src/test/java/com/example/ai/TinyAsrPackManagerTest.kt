package com.example.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TinyAsrPackManagerTest {

    @Test
    fun validatePackUrlAllowsHttpsDataPackAndRejectsHttpOrExecutables() {
        assertTrue(
            TinyAsrPackCatalog.validatePackUrl("https://cdn.example.com/tinyasr-id-int8.bin")
                is TinyAsrPackCatalog.UrlValidation.Valid
        )
        assertTrue(
            TinyAsrPackCatalog.validatePackUrl("http://insecure.example.com/model.bin")
                is TinyAsrPackCatalog.UrlValidation.Invalid
        )
        assertTrue(
            TinyAsrPackCatalog.validatePackUrl("https://cdn.example.com/libtinyasr.so")
                is TinyAsrPackCatalog.UrlValidation.Invalid
        )
        assertTrue(
            TinyAsrPackCatalog.validatePackUrl("https://cdn.example.com/payload.dex")
                is TinyAsrPackCatalog.UrlValidation.Invalid
        )
        assertTrue(
            TinyAsrPackCatalog.validatePackUrl("https://cdn.example.com/plugin.jar")
                is TinyAsrPackCatalog.UrlValidation.Invalid
        )
        assertTrue(
            TinyAsrPackCatalog.validatePackUrl("http://127.0.0.1:8080/tinyasr.bin")
                is TinyAsrPackCatalog.UrlValidation.Valid
        )
    }

    @Test
    fun sha256VerificationDetectsMatchAndMismatch() {
        val temp = File.createTempFile("tinyasr_test", ".bin")
        try {
            temp.writeText("keyscribe-model-weights-test")
            val expected = TinyAsrPackManager.computeSha256(temp)
            assertTrue(TinyAsrPackManager.verifySha256(temp, expected))
            assertTrue(TinyAsrPackManager.verifySha256(temp, expected.uppercase()))
            assertFalse(TinyAsrPackManager.verifySha256(temp, "0".repeat(64)))
        } finally {
            temp.delete()
        }
    }
}
