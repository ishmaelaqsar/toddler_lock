package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconPlaceTest {
    @Test
    fun placeSurvivesEncodeAndDecode() {
        val place = IconPlace(Edge.TOP, 0.25f)
        assertEquals(place, IconPlace.decode(place.encode()))
    }

    @Test
    fun brokenTextIsNoPlace() {
        assertNull(IconPlace.decode(null))
        assertNull(IconPlace.decode("MIDDLE:0.5"))
        assertNull(IconPlace.decode("TOP"))
    }

    @Test
    fun noPlaceIsTheDefaultCorner() {
        assertEquals(lockIconBox(W, H, TABLET, MIN, rtl = false), iconBox(null, W, H, TABLET, MIN, rtl = false, APPS))
    }

    @Test
    fun topPlaceCentresTheIconOnTheTopBar() {
        // The top bar is thinner than the minimum size, so the icon is the minimum size.
        assertEquals(Box(208, 0, 304, 96), iconBox(IconPlace(Edge.TOP, 0.1f), W, H, TABLET, MIN, rtl = false, APPS))
    }

    @Test
    fun iconStaysOnTheDisplayAtTheEnd() {
        assertEquals(Box(2440, 1480, 2560, 1600), iconBox(IconPlace(Edge.BOTTOM, 1f), W, H, TABLET, MIN, rtl = false, APPS))
    }

    @Test
    fun placeOnASideWithNoBarIsTheDefaultCorner() {
        assertEquals(
            lockIconBox(W, H, TABLET, MIN, rtl = true),
            iconBox(IconPlace(Edge.LEFT, 0.5f), W, H, TABLET, MIN, rtl = true, APPS),
        )
    }

    @Test
    fun iconMovesClearOfTheAppsButton() {
        assertEquals(Box(1340, 1480, 1460, 1600), iconBox(IconPlace(Edge.BOTTOM, 0.5f), W, H, TABLET, MIN, rtl = false, APPS))
        assertEquals(Box(1100, 1480, 1220, 1600), iconBox(IconPlace(Edge.BOTTOM, 0.49f), W, H, TABLET, MIN, rtl = false, APPS))
    }

    @Test
    fun dropGoesToTheNearestBar() {
        assertEquals(IconPlace(Edge.TOP, 0.0390625f), nearestPlace(100, 30, W, H, TABLET))
        assertEquals(IconPlace(Edge.BOTTOM, 0.5f), nearestPlace(1280, 1000, W, H, TABLET))
    }

    @Test
    fun dropNearASideWithNoBarGoesToABar() {
        assertEquals(Edge.BOTTOM, nearestPlace(5, 1100, W, H, TABLET).edge)
    }

    private companion object {
        const val W = 2560
        const val H = 1600
        const val MIN = 96
        val TABLET = Box(0, 64, 0, 120)
        val APPS = appsButtonBox(W, H, TABLET, MIN)
    }
}
