package dev.aqsar.toddlerlock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import dev.aqsar.toddlerlock.core.Hold

/** The lock icon. It shows the state of [hold]: hidden, faint after a touch, or a filling ring. */
@SuppressLint("ViewConstructor")
class HoldRing(
    context: Context,
    private val hold: Hold,
) : View(context) {
    private val icon = context.getDrawable(R.drawable.ic_lock)!!
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DISC_COLOUR }
    private val ring =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.WHITE
        }
    private val arc = RectF()

    /** While the parent moves the icon, it shows in full. */
    var moving = false
        set(value) {
            field = value
            invalidate()
        }

    init {
        contentDescription = context.getString(R.string.hold_to_unlock)
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        icon.setBounds(w / 4, h / 4, w - w / 4, h - h / 4)
        ring.strokeWidth = w / 16f
        arc.set(ring.strokeWidth, ring.strokeWidth, w - ring.strokeWidth, h - ring.strokeWidth)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (!moving && !hold.visible(now)) return
        canvas.saveLayerAlpha(null, if (hold.active || moving) OPAQUE else FAINT)
        canvas.drawCircle(width / 2f, height / 2f, width / 2f, disc)
        icon.draw(canvas)
        if (hold.active) {
            canvas.drawArc(arc, -90f, 360f * hold.progress(now), false, ring)
            postInvalidateOnAnimation()
        }
        canvas.restore()
    }

    private companion object {
        const val OPAQUE = 255
        const val FAINT = 100
        const val DISC_COLOUR = 0x80000000.toInt()
    }
}
