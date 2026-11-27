package dev.aqsar.toddlerlock.core

const val ANDROID = "android"
const val SYSTEM_UI = "com.android.systemui"

/** The decision for a window that comes to the front during a session. */
class Guard {
    enum class Action { NONE, DISMISS_SHADE, CLOSE_POWER_MENU, BOUNCE, BLOCK }

    private val bounces = ArrayDeque<Long>()

    /** While [away], the lock screen is the parent's, so the guard does nothing. */
    fun decide(
        session: Session,
        pkg: String?,
        className: String?,
        ownPackage: String,
        keyboard: String?,
        away: Boolean,
        nowMs: Long,
    ): Action =
        when {
            away -> Action.NONE

            // The power menu is a SystemUI dialog that Back closes. It can open from quick settings,
            // so the shade can be open under it.
            pkg == SYSTEM_UI && className?.contains("globalactions", ignoreCase = true) == true -> Action.CLOSE_POWER_MENU

            else -> byPackage(session, pkg, ownPackage, keyboard, nowMs)
        }

    private fun byPackage(
        session: Session,
        pkg: String?,
        ownPackage: String,
        keyboard: String?,
        nowMs: Long,
    ): Action =
        when (pkg) {
            null, ownPackage, ANDROID, keyboard, in session.allowed -> Action.NONE

            // Over an app that is not immersive, Android hands a top-edge swipe from the touched
            // window to the status bar (DisplayPolicy.requestTransientBars, transferTouch). So the
            // shade can open in spite of the overlay.
            SYSTEM_UI -> Action.DISMISS_SHADE

            else -> if (session.allowed.isEmpty()) Action.NONE else bounce(nowMs)
        }

    // A bounce that does not stick can loop. The session then fails closed into the shield.
    private fun bounce(nowMs: Long): Action {
        while (bounces.isNotEmpty() && nowMs - bounces.first() >= WINDOW_MS) bounces.removeFirst()
        if (bounces.size >= MAX_BOUNCES) return Action.BLOCK
        bounces.addLast(nowMs)
        return Action.BOUNCE
    }

    companion object {
        /** The wait after Back before a relaunch, for a foreign app that is still in front. */
        const val RECHECK_MS = 300L
        private const val WINDOW_MS = 5_000L
        private const val MAX_BOUNCES = 3
    }
}
