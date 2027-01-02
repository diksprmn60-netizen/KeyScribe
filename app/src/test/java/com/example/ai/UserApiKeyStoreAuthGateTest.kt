package com.example.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
    fun saveKey_failsWhenGoogleAccountNotVerified() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        UserApiKeyStore.syncForUser(context, null)

        val result = UserApiKeyStore.saveKey(context, "AIzaSyExampleKeyFormatOnly0123456789")
        assertTrue("Expected saveKey to fail without a verified Google account", result.isFailure)
        assertNull(UserApiKeyStore.currentKey())
    }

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
}
