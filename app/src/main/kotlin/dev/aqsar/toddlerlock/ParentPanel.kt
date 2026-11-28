package dev.aqsar.toddlerlock

import android.annotation.SuppressLint
import android.content.Context
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import dev.aqsar.toddlerlock.core.Session
import dev.aqsar.toddlerlock.core.Touch
import kotlin.math.roundToInt

/** The parent's choices after the hold and the unlock check. */
@SuppressLint("ViewConstructor")
class ParentPanel(
    context: Context,
    private val service: LockService,
    private val onClose: () -> Unit,
) : LinearLayout(context) {
    internal val touch = button { service.switchTouch() }
    internal val moreTime = button(R.string.more_time) { service.moreTime() }
    internal val moveIcon = button(R.string.move_icon) { service.moveIcon() }
    internal val endLock = button(R.string.end_lock) { service.stopLock() }
    private val timeout =
        Runnable {
            log("Parent panel closes after no tap")
            close()
        }

    init {
        orientation = VERTICAL
        visibility = GONE
        val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(padding, padding, padding, padding)
        minimumWidth = (MIN_WIDTH_DP * resources.displayMetrics.density).roundToInt()
        setBackgroundColor(TypedValue().also { context.theme.resolveAttribute(android.R.attr.colorBackground, it, true) }.data)
        listOf(touch, moreTime, moveIcon, endLock).forEach {
            addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    fun open(session: Session) {
        touch.setText(if (session.touch == Touch.BLOCKED) R.string.allow_touch else R.string.block_touch)
        // The time-up screen covers the app in both modes, so the touch mode does not matter there.
        touch.visibility = if (session.timeUp) GONE else VISIBLE
        moreTime.visibility = if (session.deadlineMs == null) GONE else VISIBLE
        visibility = VISIBLE
        // The panel blocks the app, so it closes when the parent leaves it. The lock stays.
        removeCallbacks(timeout)
        postDelayed(timeout, TIMEOUT_MS)
    }

    private fun close() {
        removeCallbacks(timeout)
        visibility = GONE
        onClose()
    }

    private fun button(
        text: Int = 0,
        action: () -> Unit,
    ) = Button(context).apply {
        if (text != 0) setText(text)
        setOnClickListener {
            close()
            action()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val PADDING_DP = 24
        const val MIN_WIDTH_DP = 280
    }
}
