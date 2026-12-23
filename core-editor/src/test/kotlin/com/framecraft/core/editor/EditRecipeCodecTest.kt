package com.framecraft.core.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditRecipeCodecTest {
    @Test
    fun roundTrip_preservesAllAdjustEffectsAndFrameFields() {
        val original = EditRecipe(
            lookId = "subway_cool",
            lookIntensity = 0.85f,
            customLutPath = "/data/user/0/com.framecraft.camera/files/luts/warm.cube",
            exposure = 0.25f,
            contrast = -0.15f,
            highlights = -0.3f,
            shadows = 0.4f,
            whites = 0.1f,
            blacks = -0.1f,
            fade = 0.2f,
            temperature = -0.22f,
            tint = 0.08f,
            saturation = -0.12f,
            grain = 0.35f,
            halation = 0.28f,
            glow = 0.14f,
            lightLeak = 0.45f,
            vignette = 0.3f,
            scratches = 0.22f,
            dust = 0.18f,
            frameStyle = FrameStyle.SPECS,
            showDateStamp = true,
            dateStampText = "'26 12 23",
            monochrome = false,
        )
        val encoded = EditRecipeCodec.encode(original)
        val decoded = EditRecipeCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun decode_legacyJsonWithoutScratchesOrDustDefaultsToZero() {
        val legacyJson = """
            {"lookId":"amber_dusk","exposure":0.1,"contrast":0.2,"grain":0.25,"frameStyle":"NEGATIVE"}
        """.trimIndent()
        val decoded = EditRecipeCodec.decode(legacyJson)
        assertNotNull(decoded)
        assertEquals("amber_dusk", decoded!!.lookId)
        assertEquals(0f, decoded.scratches, 0.0001f)
        assertEquals(0f, decoded.dust, 0.0001f)
        assertEquals(1.0f, decoded.lookIntensity, 0.0001f)
        assertEquals(FrameStyle.NEGATIVE, decoded.frameStyle)
        assertTrue(decoded.hasEffectEdits)
    }

    @Test
    fun hasEffectEdits_tracksScratchesAndDust() {
        val base = EditRecipe()
        assertFalse(base.hasEffectEdits)
        assertTrue(base.copy(scratches = 0.1f).hasEffectEdits)
        assertTrue(base.copy(dust = 0.1f).hasEffectEdits)
    }

    @Test
    fun decode_ignoresUnknownKeysFromFutureVersions() {
        val raw = """{"lookId":"studio_bw","monochrome":true,"futureParam":42}"""
        val decoded = EditRecipeCodec.decode(raw)
        assertNotNull(decoded)
        assertEquals("studio_bw", decoded!!.lookId)
        assertEquals(true, decoded.monochrome)
        assertEquals(FrameStyle.PLAIN, decoded.frameStyle)
    }

    @Test
    fun decode_invalidJsonReturnsNull() {
        assertNull(EditRecipeCodec.decode("{not-valid-json"))
    }
}
