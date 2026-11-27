package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Test

class BarGeometryTest {
    @Test
    fun iconFillsTheBottomBarAtTheTrailingEnd() {
        assertEquals(Box(2440, 1480, 2560, 1600), lockIconBox(2560, 1600, Box(0, 0, 0, 120), minSize = 96, rtl = false))
    }

    @Test
    fun trailingEndIsLeftInRightToLeft() {
        assertEquals(Box(0, 1480, 120, 1600), lockIconBox(2560, 1600, Box(0, 0, 0, 120), minSize = 96, rtl = true))
    }

    @Test
    fun minimumSizeAppliesWithNoBar() {
        assertEquals(Box(2464, 1504, 2560, 1600), lockIconBox(2560, 1600, Box(0, 0, 0, 0), minSize = 96, rtl = false))
    }

    @Test
    fun sideBarSetsTheSize() {
        assertEquals(Box(2428, 1468, 2560, 1600), lockIconBox(2560, 1600, Box(0, 0, 132, 0), minSize = 96, rtl = false))
    }
}
