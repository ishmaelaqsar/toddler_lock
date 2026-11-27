package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxTest {
    private val box = Box(10, 20, 30, 40)

    @Test
    fun containsItsLeftAndTopEdges() {
        assertTrue(box.contains(10f, 20f))
        assertTrue(box.contains(29.9f, 39.9f))
    }

    @Test
    fun excludesItsRightAndBottomEdges() {
        assertFalse(box.contains(30f, 25f))
        assertFalse(box.contains(15f, 40f))
        assertFalse(box.contains(9.9f, 25f))
    }
}
