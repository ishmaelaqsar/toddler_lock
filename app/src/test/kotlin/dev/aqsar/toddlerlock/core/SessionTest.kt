package dev.aqsar.toddlerlock.core

import dev.aqsar.toddlerlock.core.Touch.ALLOWED
import dev.aqsar.toddlerlock.core.Touch.BLOCKED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun switchTouchTogglesTheMode() {
        val session = Session(setOf("app.a"), BLOCKED)
        assertEquals(ALLOWED, session.switchTouch().touch)
        assertEquals(BLOCKED, session.switchTouch().switchTouch().touch)
    }

    @Test
    fun limitSetsTheDeadline() {
        assertEquals(61_000L, plain.withLimit(nowMs = 1_000, limitMs = 60_000).deadlineMs)
        assertNull(plain.withLimit(nowMs = 1_000, limitMs = null).deadlineMs)
    }

    @Test
    fun remainingTimeCountsToTheDeadline() {
        assertEquals(59_000L, plain.withLimit(nowMs = 0, limitMs = 60_000).remainingMs(nowMs = 1_000))
        assertNull(plain.remainingMs(nowMs = 1_000))
    }

    @Test
    fun expireMarksTheTimeUp() {
        assertTrue(plain.withLimit(nowMs = 0, limitMs = 60_000).expire().timeUp)
    }

    @Test
    fun moreTimeBeforeTheEndAddsToTheDeadline() {
        assertEquals(120_000L, plain.withLimit(nowMs = 0, limitMs = 60_000).extend(nowMs = 30_000, ms = 60_000).deadlineMs)
    }

    @Test
    fun moreTimeAfterTheEndCountsFromNow() {
        val extended = plain.withLimit(nowMs = 0, limitMs = 60_000).expire().extend(nowMs = 90_000, ms = 60_000)
        assertEquals(150_000L, extended.deadlineMs)
        assertFalse(extended.timeUp)
    }

    private val plain = Session(setOf("app.a"), ALLOWED)

    private companion object {
        const val OWN = "dev.aqsar.toddlerlock"
    }
}
