package com.framecraft.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionJsonParserTest {

    @Test
    fun parseAndValidate_stripsMarkdownFencesAndReadsValidBox() {
        val raw = """
            ```json
            {
              "crops": [
                {
                  "label": "Palm canopy",
                  "aspect_ratio": "3:4",
                  "box_2d": [120, 300, 680, 740],
                  "composition_rule": "natural_framing",
                  "recommended_lens": "2x",
                  "confidence": 0.91,
                  "tip": "Tilt up and zoom to 2x"
                }
              ]
            }
            ```
        """.trimIndent()
        val crops = VisionJsonParser.parseAndValidate(raw)
        assertEquals(1, crops.size)
        assertEquals(listOf(120, 300, 680, 740), crops[0].box2d)
        assertEquals("2x", crops[0].recommendedLens)
    }

    @Test
    fun parseAndValidate_rejectsInvertedTinyAndHugeBoxes() {
        val raw = """
            {"crops":[
              {"label":"inverted","box_2d":[700,100,200,800]},
              {"label":"tiny","box_2d":[100,100,120,120]},
              {"label":"below_min","box_2d":[100,100,200,250]},
              {"label":"above_max","box_2d":[0,0,975,975]},
              {"label":"huge","box_2d":[0,0,990,990]}
            ]}
        """.trimIndent()
        val crops = VisionJsonParser.parseAndValidate(raw)
        assertTrue("Expected all invalid boxes to be rejected, got $crops", crops.isEmpty())
    }

    @Test
    fun parseAndValidate_acceptsBoxWithinUnifiedBounds() {
        // Area = 200 * 150 / 1_000_000 = 0.03 (above 0.02 min bound, below 0.94 max bound)
        val raw = """
            {"crops":[
              {"label":"tight_subject","box_2d":[100,100,300,250]}
            ]}
        """.trimIndent()
        val crops = VisionJsonParser.parseAndValidate(raw)
        assertEquals(1, crops.size)
        assertEquals(listOf(100, 100, 300, 250), crops[0].box2d)
        assertTrue(ProviderCatalog.SYSTEM_PROMPT.contains("6% and 88%"))
    }

    @Test
    fun providerCatalog_containsFrameAiComingSoonAndCoreByokProviders() {
        val ids = ProviderCatalog.all.map { it.id }.toSet()
        val frameAi = ProviderCatalog.byId("frame_ai")
        assertNotNull(frameAi)
        assertTrue(frameAi.isComingSoon)
        assertEquals(ProviderProtocol.FRAME_AI_COMING_SOON, frameAi.protocol)

        for (expected in listOf(
            "gemini_ai_studio",
            "openrouter",
            "nvidia_build",
            "opencode_go",
            "openai",
            "anthropic",
            "groq",
            "together",
            "custom_openai",
        )) {
            assertTrue("Missing expected provider $expected", expected in ids)
        }
    }
}
