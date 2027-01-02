package com.example.ai

import com.google.firebase.ai.type.ThinkingLevel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelRegistryTest {

    @After
    fun resetRegistry() {
        GeminiModelRegistry.updateSelection(GeminiModelPreset.AUTO, "")
        GeminiModelRegistry.updateDiscoveredModels(emptyList())
    }

    @Test
    fun autoChainStartsWithHydrogenAndFallsBackToLiteThenHelium() {
        val chain = GeminiModelRegistry.resolveCandidateChain(
            selection = GeminiModelSelection(GeminiModelPreset.AUTO, ""),
            discovered = emptyList(),
        )
        assertEquals(
            listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-4-helium", "gemini-3.8-flash"),
            chain,
        )
    }

    @Test
    fun selectingHeliumOrCustomModelPlacesItFirstWithoutDuplicates() {
        val heliumChain = GeminiModelRegistry.resolveCandidateChain(
            selection = GeminiModelSelection(GeminiModelPreset.HELIUM, ""),
            discovered = emptyList(),
        )
        assertEquals("gemini-4-helium", heliumChain.first())
        assertEquals(heliumChain.distinct(), heliumChain)
        assertTrue("gemini-4-hydrogen" in heliumChain)
        assertTrue("gemini-3.5-flash-lite" in heliumChain)

        val customChain = GeminiModelRegistry.resolveCandidateChain(
            selection = GeminiModelSelection(GeminiModelPreset.CUSTOM, "models/gemini-4.5-flash"),
            discovered = listOf("gemini-4-helium", "gemini-5-neon"),
        )
        assertEquals("gemini-4.5-flash", customChain.first())
        assertTrue("gemini-5-neon" in customChain)
        assertEquals(customChain.distinct(), customChain)
    }

    @Test
    fun deprecatedModelsAreRejectedAndFilteredFromDiscovery() {
        assertFalse(GeminiModelRegistry.isValidModelId("gemini-1.5-flash"))
        assertFalse(GeminiModelRegistry.isValidModelId("gemini-2.0-pro"))
        assertFalse(GeminiModelRegistry.isValidModelId("gemini-2.5-flash-lite"))
        assertTrue(GeminiModelRegistry.isValidModelId("models/gemini-4-helium"))

        val prioritized = GeminiModelRegistry.prioritizeDiscoveredModels(
            listOf(
                "models/gemini-1.5-flash",
                "models/gemini-2.5-flash",
                "models/text-embedding-004",
                "models/gemini-4-helium",
                "models/gemini-3.5-flash-lite",
                "models/gemini-4-hydrogen",
            )
        )
        assertEquals(
            listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-4-helium"),
            prioritized,
        )
    }

    @Test
    fun thinkingLevelMatchesModelFamilyRequirements() {
        assertEquals(ThinkingLevel.LOW, GeminiModelRegistry.resolveThinkingLevel("gemini-4-hydrogen"))
        assertEquals(ThinkingLevel.LOW, GeminiModelRegistry.resolveThinkingLevel("gemini-4-helium"))
        assertEquals(ThinkingLevel.LOW, GeminiModelRegistry.resolveThinkingLevel("gemini-3.8-flash"))
        assertEquals(ThinkingLevel.MINIMAL, GeminiModelRegistry.resolveThinkingLevel("gemini-3.5-flash-lite"))
    }

    @Test
    fun modelUnavailableErrorTriggersFailoverExceptOnAuthOrAppCheck() {
        assertTrue(GeminiModelRegistry.isModelUnavailableError(404, "Not found"))
        assertTrue(GeminiModelRegistry.isModelUnavailableError(400, "Model gemini-x is deprecated and no longer available"))
        assertTrue(GeminiModelRegistry.isModelUnavailableError(null, "Model not found for generateContent"))

        assertFalse(GeminiModelRegistry.isModelUnavailableError(403, "App Check token invalid"))
        assertFalse(GeminiModelRegistry.isModelUnavailableError(401, "API key rejected"))
        assertFalse(GeminiModelRegistry.isModelUnavailableError(400, "Invalid JSON schema property"))
    }
}
