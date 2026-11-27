package dev.aqsar.toddlerlock.core

import dev.aqsar.toddlerlock.core.Touch.ALLOWED
import dev.aqsar.toddlerlock.core.Touch.BLOCKED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {
    @Test
    fun tileLocksTheAppInFront() {
        assertEquals(Session(setOf("app.video"), BLOCKED), Session.fromTile(front = "app.video", ownPackage = OWN))
    }

    @Test
    fun tileLocksNoAppWhenNoneIsKnown() {
        for (front in listOf(null, OWN, "android")) {
            assertEquals(Session(emptySet(), BLOCKED), Session.fromTile(front, ownPackage = OWN))
        }
    }

    @Test
    fun severalAppsMakeAMultiAppSession() {
        assertTrue(Session(setOf("app.a", "app.b"), ALLOWED).multiApp)
        assertFalse(Session(setOf("app.a"), ALLOWED).multiApp)
    }

    @Test
    fun blockedKeepsTheApps() {
        assertEquals(Session(setOf("app.a"), BLOCKED), Session(setOf("app.a"), ALLOWED).blocked())
    }

    private companion object {
        const val OWN = "dev.aqsar.toddlerlock"
    }
}
