package dev.aqsar.toddlerlock

import android.app.Activity
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import java.util.concurrent.atomic.AtomicInteger

/** An app under the lock for the end-to-end tests. It counts the touches that reach it. */
open class FixtureActivity : Activity() {
    override fun onResume() {
        super.onResume()
        resumed = true
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) touches.incrementAndGet()
        return super.dispatchTouchEvent(event)
    }

    companion object {
        val touches = AtomicInteger()

        @Volatile
        var resumed = false
    }
}

class PlainFixtureActivity : FixtureActivity()

/** Like a full-screen video player: the bars show only for a short time after a swipe. */
class ImmersiveFixtureActivity : FixtureActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The window has no content view, so it has no decor view yet: `window.insetsController`
        // throws here. `window.decorView` makes the decor view first.
        window.decorView.windowInsetsController?.run {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }
}
