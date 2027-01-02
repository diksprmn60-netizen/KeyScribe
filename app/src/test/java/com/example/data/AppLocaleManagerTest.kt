package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLocaleManagerTest {

    @Test
    fun shortLanguageCodeNormalizesTags() {
        assertEquals("id", shortLanguageCode("id-ID"))
        assertEquals("en", shortLanguageCode("en_US"))
        assertEquals("ID", languagePillBadge("id-ID"))
    }

    @Test
    fun normalizeDecimalForMathConvertsCommaDecimalsForIndonesianOnly() {
        assertEquals("3.5 + 2.25", normalizeDecimalForMath("3,5 + 2,25", "id-ID"))
        assertEquals("3.5 + 2.25", normalizeDecimalForMath("3,5 + 2,25", "de"))
        assertEquals("3,5 + 2,25", normalizeDecimalForMath("3,5 + 2,25", "en-US"))
    }

    @Test
    fun normalizeDecimalForMathPreservesFunctionArgumentCommas() {
        assertEquals("gcd(12, 8)", normalizeDecimalForMath("gcd(12, 8)", "id-ID"))
        assertEquals("int(x^2, 0, 1)", normalizeDecimalForMath("int(x^2, 0, 1)", "id"))
    }

    @Test
    fun appLanguageFromCodeDefaultsToEnglish() {
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromCode("id"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("unknown"))
    }
}
