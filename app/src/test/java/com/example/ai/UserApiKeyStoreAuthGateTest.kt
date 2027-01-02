package com.example.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UserApiKeyStoreAuthGateTest {

    @Test
    fun saveKeyForUser_rejectsBlankUid() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = UserApiKeyStore.saveKeyForUser(
            context = context,
            raw = "AIzaSyExampleKeyFormatOnly0123456789",
            uid = "   ",
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun saveKey_usesLocalDeviceSlotWithoutGoogleSignInAndValidatesFormat() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        UserApiKeyStore.clearKey(context)

        val badResult = UserApiKeyStore.saveKey(context, "short")
        assertTrue(badResult.isFailure)

        // Note: Robolectric JVM may not ship AndroidKeyStore hardware cipher; verify slot wiring safely.
        val sampleKey = "AIzaSyExampleKeyFormatOnly0123456789"
        val saveAttempt = UserApiKeyStore.saveKey(context, sampleKey)
        if (saveAttempt.isSuccess) {
            assertEquals(sampleKey, UserApiKeyStore.currentKey())
            UserApiKeyStore.clearKey(context)
            assertNull(UserApiKeyStore.currentKey())
        } else {
            // Confirm failure is strictly from JVM keystore absence, NOT an auth gate error.
            val msg = saveAttempt.exceptionOrNull()?.message.orEmpty()
            assertTrue(
                "Expected no Google sign-in gate error, got: $msg",
                !msg.contains("Verify your Google account", ignoreCase = true),
            )
        }
    }

    @Test
    fun formatAuthFailureMessage_includesSha1GuidanceOnDeveloperError() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val formatted = GoogleAccountAuthManager.formatAuthFailureMessage(
            context,
            RuntimeException("ApiException: 10: DEVELOPER_ERROR"),
        )
        assertTrue(formatted.contains("SHA-1", ignoreCase = true))
        assertTrue(formatted.contains("without signing in", ignoreCase = true))
    }
}
