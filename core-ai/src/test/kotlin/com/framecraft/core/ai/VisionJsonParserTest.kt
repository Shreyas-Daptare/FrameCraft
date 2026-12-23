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
        assertTrue(ProviderCatalog.SYSTEM_PROMPT.contains("8% and 78%"))
    }

    @Test
    fun parseAndValidate_ranksByScoreThenConfidenceAndSnapsAspect() {
        val raw = """
            {"scene_summary":"Coastal vista framed by dark foliage","crops":[
              {"label":"Lower","score":71,"confidence":0.95,"box_2d":[100,100,600,600]},
              {"label":"Hero Cove","why":"Leading surf line","score":92,"confidence":0.85,"box_2d":[200,150,550,450]},
              {"label":"Tie","score":71,"confidence":0.99,"box_2d":[300,300,700,700]}
            ]}
        """.trimIndent()
        val crops = VisionJsonParser.parseAndValidate(raw)
        assertEquals(listOf("Hero Cove", "Tie", "Lower"), crops.map { it.label })

        val snapped = VisionJsonParser.snapBoxToViewfinderAspect(listOf(200, 150, 550, 450))
        val h = snapped[2] - snapped[0]
        val w = snapped[3] - snapped[1]
        assertEquals("Normalized box must be square to match pre-cropped viewfinder aspect", h, w)
        assertTrue(snapped.all { it in 0..1000 })
    }

    @Test
    fun frameSanitizer_centerCropMatchesTargetAspect() {
        // 3000x4000 (3:4) cropped to 1:1 -> centered 3000x3000
        val square = FrameSanitizer.computeCenterCropRect(3000, 4000, 1.0f)
        assertEquals(listOf(0, 500, 3000, 3000), square.toList())

        // 3000x4000 (3:4) cropped to 9:16 -> narrow center strip
        val tall = FrameSanitizer.computeCenterCropRect(3000, 4000, 0.5625f)
        assertEquals(2250, tall[2])
        assertEquals(4000, tall[3])
        assertEquals(375, tall[0])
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
