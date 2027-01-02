package com.example.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppStringCatalogTest {

    @Test
    fun englishAndIndonesianJsonPacksLoadWithFullKeyParity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppStringCatalog.clearCache()

        val en = AppStringCatalog.load(context, AppLanguage.ENGLISH)
        val id = AppStringCatalog.load(context, AppLanguage.INDONESIAN)

        assertTrue("Expected en.json to contain UI strings", en.keyCount >= 50)
        assertEquals(
            "Expected id.json and en.json to share identical keys",
            en.keys(),
            id.keys(),
        )
        assertEquals("Paste", en.get("byok_paste_btn"))
        assertEquals("Tempel", id.get("byok_paste_btn"))
        assertEquals("Clipboard empty", en.get("prompter_empty_idle"))
        assertEquals("Papan klip kosong", id.get("prompter_empty_idle"))
    }

    @Test
    fun missingKeyFallsBackToEnglishThenProvidedFallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = AppStringCatalog.load(context, AppLanguage.INDONESIAN)
        assertEquals("Custom Fallback", id.get("__non_existent_key__", "Custom Fallback"))
    }
}
