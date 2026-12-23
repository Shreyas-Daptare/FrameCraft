package com.framecraft.core.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CubeLutParserTest {
    private val valid2x2x2 = """
        # Sample identity LUT
        TITLE "Identity Test"
        LUT_3D_SIZE 2
        0.0 0.0 0.0
        1.0 0.0 0.0
        0.0 1.0 0.0
        1.0 1.0 0.0
        0.0 0.0 1.0
        1.0 0.0 1.0
        0.0 1.0 1.0
        1.0 1.0 1.0
    """.trimIndent()

    @Test
    fun parse_valid2x2x2CubeWithCommentsAndTitle() {
        val parsed = CubeLutParser.parse(valid2x2x2)
        assertEquals("Identity Test", parsed.title)
        assertEquals(2, parsed.size)
        assertEquals(2 * 2 * 2 * 3, parsed.rgbFlat.size)
    }

    @Test
    fun loadFromFile_handlesNullBlankAndLegacyBareTitlesGracefully() {
        assertNull(CubeLutParser.loadFromFile(null))
        assertNull(CubeLutParser.loadFromFile(""))
        assertNull(CubeLutParser.loadFromFile("Warm35.cube"))
    }

    @Test
    fun saveAndParse_persistsAndReloadsCubeFile() {
        val tempDir = Files.createTempDirectory("fc_luts_test").toFile()
        try {
            val (file, parsed) = CubeLutParser.saveAndParse(tempDir, valid2x2x2)
            assertTrue(file.exists())
            assertTrue(file.name.endsWith(".cube"))
            val reloaded = CubeLutParser.loadFromFile(file.absolutePath)
            assertNotNull(reloaded)
            assertEquals(parsed, reloaded)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun saveAndParse_invalidContentLeavesNoOrphanFile() {
        val tempDir = Files.createTempDirectory("fc_luts_invalid").toFile()
        try {
            val failed = runCatching { CubeLutParser.saveAndParse(tempDir, "LUT_3D_SIZE 2\n0.0 0.0 0.0\n") }
            assertTrue(failed.isFailure)
            assertEquals(0, tempDir.listFiles()?.size ?: 0)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun parse_missingSizeThrows() {
        CubeLutParser.parse("0.0 0.0 0.0\n1.0 1.0 1.0\n")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parse_wrongEntryCountThrows() {
        CubeLutParser.parse("LUT_3D_SIZE 2\n0.0 0.0 0.0\n1.0 0.0 0.0\n")
    }

    @Test
    fun editRecipe_dirtyDotFlagsReflectEdits() {
        val base = EditRecipe()
        assertFalse(base.hasAdjustEdits)
        assertFalse(base.hasEffectEdits)
        assertFalse(base.hasFrameEdits)

        assertTrue(base.copy(exposure = 0.2f).hasAdjustEdits)
        assertTrue(base.copy(whites = 0.1f).hasAdjustEdits)
        assertTrue(base.copy(blacks = -0.1f).hasAdjustEdits)
        assertTrue(base.copy(grain = 0.15f).hasEffectEdits)
        assertTrue(base.copy(scratches = 0.15f).hasEffectEdits)
        assertTrue(base.copy(dust = 0.15f).hasEffectEdits)
        assertTrue(base.copy(frameStyle = FrameStyle.SPECS).hasFrameEdits)
        assertTrue(base.copy(showDateStamp = true).hasFrameEdits)
    }
}
