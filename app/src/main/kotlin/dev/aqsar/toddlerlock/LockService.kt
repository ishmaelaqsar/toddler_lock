package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import dev.aqsar.toddlerlock.core.Guard
import dev.aqsar.toddlerlock.core.SYSTEM_UI
import dev.aqsar.toddlerlock.core.Session
import dev.aqsar.toddlerlock.core.Touch

class LockService : AccessibilityService() {
    internal var overlays: Overlays? = null
        private set
    internal var session: Session? = null
        private set
    private var guard = Guard()
    private val handler = Handler(Looper.getMainLooper())

    /** The package of the last app in front, in memory only, so the tile knows what to shield. */
    private var front: String? = null

    val locked get() = session != null

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopLock()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString()
        val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
        // The shade and the keyboard sit over an app, so they do not change the app in front.
        if (pkg != null && pkg != SYSTEM_UI && pkg != keyboard) front = pkg
        val session = session ?: return
        when (guard.decide(session, pkg, packageName, keyboard, SystemClock.uptimeMillis())) {
            Guard.Action.NONE -> Unit
            Guard.Action.DISMISS_SHADE -> dismissShade()
            Guard.Action.BOUNCE -> bounce(pkg!!)
            Guard.Action.BLOCK -> setSession(session.blocked())
        }
    }

    override fun onInterrupt() = Unit

    /** Shields the app in front, for the tile. */
    fun startShield() = startLock(Session.fromTile(front, packageName))

    /** Starts a touch-allowed session for the picked apps, and opens them. */
    fun startApps(allowed: Set<String>) {
        startLock(Session(allowed, Touch.ALLOWED))
        openHome()
    }

    internal fun startLock(session: Session) {
        dismissShade()
        guard = Guard()
        if (overlays == null) overlays = Overlays(this, ::stopLock, ::openHome).apply { show() }
        setSession(session)
    }

    fun stopLock() {
        handler.removeCallbacksAndMessages(null)
        overlays?.remove()
        overlays = null
        session = null
    }

    private fun setSession(session: Session) {
        this.session = session
        overlays?.shield?.setMode(session.touch, session.multiApp)
    }

    // Back first, because it closes a foreign screen inside the allowed app, for example a browser tab.
    private fun bounce(foreign: String) {
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ if (front == foreign) openHome() }, Guard.RECHECK_MS)
    }

    /** Opens the allowed app, or the child launcher when the session has several apps. */
    private fun openHome() {
        val session = session ?: return
        val intent =
            if (session.multiApp) {
                Intent(this, ChildLauncherActivity::class.java)
            } else {
                session.allowed.firstOrNull()?.let(packageManager::getLaunchIntentForPackage)
            }
        intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(::startActivity)
    }

    private fun dismissShade() = performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)

    companion object {
        /** The connected service, for the tile and the tests. It is null while the service is off. */
        @SuppressLint("StaticFieldLeak") // Cleared in onUnbind, so it never outlives the service.
        @Volatile
        var instance: LockService? = null
            private set
    }
}
