package com.framecraft.core.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSheetComposerTest {

    @Test
    fun calculator_nineFramesLayOutAsThreeByThreeWithoutOverlap() {
        val layout = ContactSheetLayoutCalculator.compute(itemCount = 9)

        // 56 * 2 + 420 * 3 + 28 * 2
        assertEquals(1428, layout.width)
        // 56 * 2 + 110 + 96 + (560 + 56) * 3 + 28 * 2
        assertEquals(2222, layout.height)
        assertEquals(110, layout.headerHeight)
        assertEquals(96, layout.footerHeight)
        assertEquals(9, layout.cells.size)

        layout.cells.forEachIndexed { index, cell ->
            val row = index / 3
            val column = index % 3
            assertEquals(56 + column * (420 + 28), cell.left)
            assertEquals(56 + 110 + row * (560 + 56 + 28), cell.top)
            assertEquals(420, cell.width)
            assertEquals(560, cell.height)
            assertEquals(index, cell.index)
        }
        assertCellsDoNotOverlap(layout.cells)

        val footerTop = layout.height - layout.footerHeight - 56
        layout.cells.forEach { cell ->
            val labelBottom = cell.top + cell.height + ContactSheetLayoutCalculator.LABEL_ROW_HEIGHT
            assertTrue("cell ${cell.index} and its label must end above the footer", labelBottom <= footerTop)
        }
    }

    @Test
    fun calculator_clampsItemCountBelowOneAndAboveNine() {
        assertEquals(ContactSheetLayoutCalculator.compute(1), ContactSheetLayoutCalculator.compute(0))
        assertEquals("▸ 01", ContactSheetLayoutCalculator.compute(0).cells.single().label)

        assertEquals(ContactSheetLayoutCalculator.compute(9), ContactSheetLayoutCalculator.compute(15))
        assertEquals("▸ 09", ContactSheetLayoutCalculator.compute(15).cells.last().label)
    }

    @Test
    fun calculator_heroIndexMarksExactlyThatCell() {
        val layout = ContactSheetLayoutCalculator.compute(itemCount = 5, heroIndex = 3)

        assertEquals(listOf(3), layout.cells.filter { it.isHero }.map { it.index })
        assertTrue(layout.cells[3].isHero)

        for (heroIndex in listOf(null, -1, 5, 99)) {
            val cells = ContactSheetLayoutCalculator.compute(5, heroIndex = heroIndex).cells
            assertFalse("heroIndex $heroIndex is out of range", cells.any { it.isHero })
        }
    }

    @Test
    fun calculator_labelsRunFrom01To09() {
        val labels = ContactSheetLayoutCalculator.compute(9).cells.map { it.label }

        assertEquals(listOf("▸ 01", "▸ 02", "▸ 03", "▸ 04", "▸ 05", "▸ 06", "▸ 07", "▸ 08", "▸ 09"), labels)
        assertEquals("▸ 01", ContactSheetLayoutCalculator.compute(1).cells.single().label)
    }

    @Test
    fun calculator_threeItemsFitASingleRow() {
        val layout = ContactSheetLayoutCalculator.compute(itemCount = 3)

        assertEquals(listOf(166), layout.cells.map { it.top }.distinct())
        // 56 * 2 + 110 + 96 + (560 + 56)
        assertEquals(934, layout.height)
        assertEquals(1428, layout.width)

        val fourthRowHeight = 560 + 56 + 28
        assertEquals(layout.height + fourthRowHeight, ContactSheetLayoutCalculator.compute(4).height)
    }

    @Test
    fun calculator_columnsNeverDropBelowOneNorExceedItemCount() {
        val singleColumn = ContactSheetLayoutCalculator.compute(itemCount = 3, columns = 0)
        assertEquals(3, singleColumn.cells.map { it.top }.distinct().size)
        // 56 * 2 + 420
        assertEquals(532, singleColumn.width)

        val pair = ContactSheetLayoutCalculator.compute(itemCount = 2, columns = 5)
        assertEquals(1, pair.cells.map { it.top }.distinct().size)
        // 56 * 2 + 420 * 2 + 28: no empty third column
        assertEquals(980, pair.width)
    }

    @Test
    fun calculator_heroIndexSelectionSupportsFirstMiddleAndLastFrame() {
        for (target in listOf(0, 4, 8)) {
            val layout = ContactSheetLayoutCalculator.compute(itemCount = 9, heroIndex = target)
            assertEquals(listOf(target), layout.cells.filter { it.isHero }.map { it.index })
        }

        val singleHero = ContactSheetLayoutCalculator.compute(itemCount = 1, heroIndex = 0)
        assertTrue(singleHero.cells.single().isHero)
        val singleOutOfRange = ContactSheetLayoutCalculator.compute(itemCount = 1, heroIndex = 1)
        assertFalse(singleOutOfRange.cells.single().isHero)
    }

    @Test
    fun frameMetrics_scaleProportionallyForLandscapeFourThreeAndSixteenNine() {
        val portrait = FrameComposer.computeMetrics(3000, 4000, FrameStyle.SPECS)
        val land43 = FrameComposer.computeMetrics(4000, 3000, FrameStyle.SPECS)
        val land169 = FrameComposer.computeMetrics(3840, 2160, FrameStyle.SPECS)

        // 4:3 portrait and landscape share minDim = 3000, so border, mat, and typography match identically
        assertEquals(portrait.sidePad, land43.sidePad)
        assertEquals(portrait.topPad, land43.topPad)
        assertEquals(portrait.bottomPad, land43.bottomPad)
        assertEquals(portrait.specsTitleSize, land43.specsTitleSize, 0.01f)
        assertEquals(portrait.specsSubSize, land43.specsSubSize, 0.01f)
        assertEquals(portrait.quartzDigitHeight, land43.quartzDigitHeight, 0.01f)
        assertEquals(portrait.quartzMargin, land43.quartzMargin, 0.01f)

        // 16:9 landscape scales down from minDim = 2160 (NOT width = 3840)
        assertEquals(2160, land169.minDim)
        assertTrue(land169.sidePad < land43.sidePad)
        assertTrue(land169.bottomPad < land43.bottomPad)
        assertTrue(land169.quartzDigitHeight < land43.quartzDigitHeight)
        assertTrue(land169.sidePad * 2 < 3840 * 0.08f)

        // Negative sprocket holes distribute evenly across wide landscape strip with positive gap
        val neg169 = FrameComposer.computeMetrics(3840, 2160, FrameStyle.NEGATIVE)
        val neg43 = FrameComposer.computeMetrics(4000, 3000, FrameStyle.NEGATIVE)
        assertTrue("16:9 negative strip should have more sprocket holes than 4:3", neg169.negativeHoleCount > neg43.negativeHoleCount)
        assertTrue("sprocket step must exceed hole width", neg169.negativeHoleStep > neg169.negativeHoleWidth)
        assertTrue("negative text must stay inside inner band below top sprockets", neg169.negativeMarkTextSize < neg169.topPad * 0.35f)
    }

    private fun assertCellsDoNotOverlap(cells: List<ContactSheetCell>) {
        for (i in cells.indices) {
            for (j in i + 1 until cells.size) {
                val a = cells[i]
                val b = cells[j]
                val overlapsX = a.left < b.left + b.width && b.left < a.left + a.width
                val overlapsY = a.top < b.top + b.height && b.top < a.top + a.height
                assertFalse("cells ${a.index} and ${b.index} overlap", overlapsX && overlapsY)
            }
        }
    }
}
