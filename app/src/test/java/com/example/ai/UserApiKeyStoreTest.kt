package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UserApiKeyStoreTest {

    @Test
    fun validateKeyFormat_rejectsBlankWhitespaceAndTooShort() {
        assertNotNull(UserApiKeyStore.validateKeyFormat(""))
        assertNotNull(UserApiKeyStore.validateKeyFormat("   "))
        assertNotNull(UserApiKeyStore.validateKeyFormat("short-key"))
        assertNotNull(UserApiKeyStore.validateKeyFormat("AIzaSyFake key with spaces 12345"))
        assertNotNull(UserApiKeyStore.validateKeyFormat("AIzaSyFake\nWithNewline123456"))
    }

    @Test
    fun validateKeyFormat_acceptsValidLookingKey() {
        assertNull(UserApiKeyStore.validateKeyFormat("AIzaSyExampleKeyFormatOnly0123456789"))
        assertNull(UserApiKeyStore.validateKeyFormat("  AIzaSyExampleKeyFormatOnly0123456789  "))
    }

    @Test
    fun maskKey_hidesMiddleCharacters() {
        assertEquals("AIza••••••6789", UserApiKeyStore.maskKey("AIzaSyExampleKey0123456789"))
        assertEquals("••••••••", UserApiKeyStore.maskKey("short"))
    }
}
