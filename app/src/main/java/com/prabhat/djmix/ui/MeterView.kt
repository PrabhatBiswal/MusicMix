package com.prabhat.djmix.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.prabhat.djmix.R

/** Vertical level meter: green to 70 %, amber to 90 %, red above. */
class MeterView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    /** Set on every UI tick; redraws only when the lit height moves a pixel (a decaying level changes for half a minute after the sound stops). */
    var level = 0f
        set(v) { val old = top(); field = v.coerceIn(0f, 1f); if (top() != old) invalidate() }

    /** The first lit pixel row, as [onDraw] clips it: the setter and the drawing must round the same way. */
    private fun top() = Math.round(height * (1 - level))

    private val d = resources.displayMetrics.density
    private val bg = Paint().apply { color = context.getColor(R.color.control_dim) }
    private val ok = Paint().apply { color = context.getColor(R.color.meter_ok) }
    private val hot = Paint().apply { color = context.getColor(R.color.meter_hot) }
    private val clip = Paint().apply { color = context.getColor(R.color.meter_clip) }
    private val rect = RectF()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        rect.set(0f, 0f, w, h)
        c.drawRoundRect(rect, 3 * d, 3 * d, bg)
        val top = top().toFloat()
        c.save()
        c.clipRect(0f, top, w, h)
        c.drawRect(0f, h * 0.3f, w, h, ok)
        c.drawRect(0f, h * 0.1f, w, h * 0.3f, hot)
        c.drawRect(0f, 0f, w, h * 0.1f, clip)
        c.restore()
    }
}
