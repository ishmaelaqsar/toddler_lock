package dev.aqsar.toddlerlock.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FrontTest {
    private val launchable = { pkg: String -> pkg in setOf(VIDEO, OTHER) }

    @Test
    fun appWithALaunchIconComesToTheFront() {
        assertEquals(OTHER, frontAfter(VIDEO, OTHER, KEYBOARD, launchable))
    }

    @Test
    fun windowWithNoLaunchIconKeepsTheApp() {
        assertEquals(VIDEO, frontAfter(VIDEO, "com.google.android.gms", KEYBOARD, launchable))
    }

    @Test
    fun shadeKeyboardAndUnknownKeepTheApp() {
        assertEquals(listOf(VIDEO, VIDEO, VIDEO), listOf(SYSTEM_UI, KEYBOARD, null).map { frontAfter(VIDEO, it, KEYBOARD) { true } })
    }

    private companion object {
        const val VIDEO = "com.example.video"
        const val OTHER = "com.example.other"
        const val KEYBOARD = "com.example.keyboard"
    }
}
