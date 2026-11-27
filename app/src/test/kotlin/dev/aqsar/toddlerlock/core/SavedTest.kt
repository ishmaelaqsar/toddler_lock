package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedTest {
    @Test
    fun sessionComesBackInTheSameBoot() {
        val session = Session(setOf("app.video", "app.draw"), Touch.ALLOWED, deadlineMs = 1_234, timeUp = true)
        assertEquals(session, restore(session.encode(BOOT), BOOT))
    }

    @Test
    fun sessionWithNoAppAndNoLimitComesBack() {
        val session = Session(emptySet(), Touch.BLOCKED)
        assertEquals(session, restore(session.encode(BOOT), BOOT))
    }

    @Test
    fun sessionFromAnotherBootIsDropped() {
        assertNull(restore(Session(setOf("app.video"), Touch.BLOCKED).encode(BOOT), BOOT + 1))
    }

    @Test
    fun nothingSavedGivesNoSession() {
        assertNull(restore(null, BOOT))
    }

    @Test
    fun brokenTextGivesNoSession() {
        for (text in listOf("", "broken", "7|SIDEWAYS||false|app.video", "7|BLOCKED|soon|false|")) assertNull(restore(text, BOOT))
    }

    private companion object {
        const val BOOT = 7
    }
}
