package dev.aqsar.toddlerlock

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

class LockService : AccessibilityService() {
    internal var overlays: Overlays? = null
        private set

    val locked get() = overlays != null

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopLock()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // Over an app that is not immersive, Android hands a top-edge swipe from the touched window
        // to the status bar (DisplayPolicy.requestTransientBars, transferTouch). So the shade can
        // open in spite of the shield.
        if (locked && SYSTEM_UI.contentEquals(event.packageName)) dismissShade()
    }

    override fun onInterrupt() = Unit

    fun startLock() {
        dismissShade()
        if (overlays == null) overlays = Overlays(this, ::stopLock).apply { show() }
    }

    fun stopLock() {
        overlays?.remove()
        overlays = null
    }

    private fun dismissShade() = performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)

    companion object {
        private const val SYSTEM_UI = "com.android.systemui"

        /** The connected service, for the tile and the tests. It is null while the service is off. */
        @SuppressLint("StaticFieldLeak") // Cleared in onUnbind, so it never outlives the service.
        @Volatile
        var instance: LockService? = null
            private set
    }
}
