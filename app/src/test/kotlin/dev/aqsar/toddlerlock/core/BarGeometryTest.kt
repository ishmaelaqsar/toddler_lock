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

    @Test
    fun sidesTakeTheLargestInsetPerSide() {
        assertEquals(Box(0, 64, 10, 120), barSides(listOf(Box(0, 0, 0, 96), Box(0, 64, 0, 120), Box(0, 48, 10, 0))))
    }

    @Test
    fun oneStripPerSideWithAnInset() {
        assertEquals(
            Strips(top = Box(0, 0, 2560, 64), bottom = Box(0, 1480, 2560, 1600), left = null, right = null),
            strips(2560, 1600, Box(0, 64, 0, 120)),
        )
    }

    @Test
    fun sideStripsSpanTheHeight() {
        assertEquals(
            Strips(top = null, bottom = null, left = Box(0, 0, 96, 1600), right = Box(2464, 0, 2560, 1600)),
            strips(2560, 1600, Box(96, 0, 96, 0)),
        )
    }

    @Test
    fun navigationBarIsKnownWithAnInsetOnAnySide() {
        assertEquals(listOf(false, true, true), listOf(Box(0, 0, 0, 0), Box(0, 0, 0, 120), Box(96, 0, 0, 0)).map(::navKnown))
    }

    @Test
    fun appsButtonSitsInTheCentreOfTheBottomStrip() {
        assertEquals(Box(1220, 1480, 1340, 1600), appsButtonBox(2560, 1600, Box(0, 0, 0, 120), minSize = 96))
    }
}
