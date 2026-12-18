package com.jarvis.app

import android.content.Context
import android.os.BatteryManager
import android.os.PowerManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class JarvisState {
    BOOT, IDLE, LISTENING, THINKING, SPEAKING, CALL
}

class ArcReactorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var state = JarvisState.BOOT
    private val startedAt = SystemClock.uptimeMillis()
    private var lowBatteryNoticeSent = false
    private var simpleMode = false
    var onLowBatteryMode: (() -> Unit)? = null

    fun setState(value: JarvisState) {
        if (state != value) {
            state = value
            invalidate()
        }
    }

    fun setSimpleMode(enabled: Boolean) {
        simpleMode = enabled
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = (SystemClock.uptimeMillis() - startedAt) / 1000f
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) * 0.34f
        val amber = state == JarvisState.CALL
        val color = if (amber) 0xFFFFB547.toInt() else 0xFF39D9FF.toInt()
        if (simpleMode) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            paint.color = color
            paint.alpha = 180
            canvas.drawCircle(cx, cy, radius, paint)
            paint.strokeWidth = 3f
            canvas.drawCircle(cx, cy, radius * 0.62f, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy, radius * 0.25f, paint)
            return
        }
        if (isBatterySaverActive()) {
            if (!lowBatteryNoticeSent) {
                lowBatteryNoticeSent = true
                post { onLowBatteryMode?.invoke() }
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = color
            paint.alpha = 100
            canvas.drawCircle(cx, cy, radius * 1.25f, paint)
            paint.strokeWidth = 6f
            paint.alpha = 220
            canvas.drawCircle(cx, cy, radius, paint)
            paint.style = Paint.Style.FILL
            paint.alpha = 180
            canvas.drawCircle(cx, cy, radius * 0.36f, paint)
            return
        }
        lowBatteryNoticeSent = false
        val pulse = 0.82f + 0.18f * sin(now * if (state == JarvisState.SPEAKING) 9f else 1.5f)
        val speed = when (state) {
            JarvisState.BOOT -> 190f
            JarvisState.THINKING -> 330f
            JarvisState.LISTENING -> 100f
            else -> 24f
        }
        val rotation = now * speed

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = color
        paint.alpha = 45
        canvas.drawCircle(cx, cy, radius * 1.45f, paint)
        canvas.drawCircle(cx, cy, radius * 1.28f, paint)

        paint.strokeWidth = 4f
        paint.alpha = (135 * pulse).toInt()
        canvas.drawCircle(cx, cy, radius, paint)

        paint.strokeWidth = 5f
        paint.alpha = (225 * pulse).toInt()
        val bounds = RectF(cx - radius * 0.83f, cy - radius * 0.83f, cx + radius * 0.83f, cy + radius * 0.83f)
        for (index in 0 until 3) {
            val start = rotation + index * 120f
            canvas.drawArc(bounds, start, 76f, false, paint)
        }

        paint.style = Paint.Style.FILL
        paint.alpha = (110 * pulse).toInt()
        canvas.drawCircle(cx, cy, radius * 0.48f, paint)
        paint.alpha = 255
        canvas.drawCircle(cx, cy, radius * 0.28f, paint)

        if (state == JarvisState.LISTENING) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.alpha = 220
            for (index in 0 until 32) {
                val angle = index * (2f * PI.toFloat() / 32f)
                val activity = (0.25f + 0.75f * (0.5f + 0.5f * sin(now * 8f + index * 1.7f)))
                val inner = radius * 1.02f
                val outer = inner + radius * 0.08f + radius * 0.25f * activity
                canvas.drawLine(
                    cx + cos(angle) * inner,
                    cy + sin(angle) * inner,
                    cx + cos(angle) * outer,
                    cy + sin(angle) * outer,
                    paint
                )
            }
        }

        if (state == JarvisState.BOOT) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            paint.alpha = (180 * (0.5f + 0.5f * sin(now * 2f))).toInt()
            canvas.drawLine(cx - radius * 1.8f, cy, cx - radius * 1.18f, cy, paint)
            canvas.drawLine(cx + radius * 1.18f, cy, cx + radius * 1.8f, cy, paint)
            canvas.drawLine(cx, cy - radius * 1.8f, cx, cy - radius * 1.18f, paint)
            canvas.drawLine(cx, cy + radius * 1.18f, cx, cy + radius * 1.8f, paint)
        }
        postInvalidateOnAnimation()
    }

    private fun isBatterySaverActive(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (powerManager.isPowerSaveMode) return true
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val capacity = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return capacity in 0..15 && !batteryManager.isCharging
    }
}
