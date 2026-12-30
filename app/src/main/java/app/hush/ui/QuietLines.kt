package app.hush.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fine lines that ripple while apps can see something. [level] is how much they see: at 0 the lines settle into a
 * single flat one, and nothing moves any more. A view this small keeps only [count] of them.
 */
@SuppressLint("ViewConstructor")
class QuietLines(context: Context, private val tone: Tone, private val count: Int, weight: Float, private val rest: Int = tone.ink) : View(context) {
    private val paint = stroke(weight * resources.displayMetrics.density)
    private val path = Path()
    private val steps = if (count > 20) 64 else 28

    // Narrow at both ends, so the lines always meet there.
    private val ends = FloatArray(steps + 1) { sin(PI * it / steps).coerceAtLeast(0.0).pow(1.6).toFloat() }
    private var height = 0f
    private var time = 0f
    private var last = 0L
    private var settling: ValueAnimator? = null

    var level = -1f
        set(value) {
            if (field == value) return
            val first = field < 0
            field = value
            settling?.cancel()
            if (first) height = value
            else settling = ValueAnimator.ofFloat(height, value).apply {
                duration = 1100
                interpolator = Settle
                addUpdateListener {
                    height = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
            invalidate()
        }

    /** Carries on where the lines of the other theme were. */
    fun follow(other: QuietLines) {
        time = other.time
        last = other.last
        level = other.level
        height = other.height
    }

    private var loud: Shader? = null
    private var quiet: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fun fading(from: Int, to: Int) = LinearGradient(
            0f, 0f, w.toFloat(), 0f, intArrayOf(from and 0xFFFFFF, from, to, to and 0xFFFFFF), floatArrayOf(0f, 0.22f, 0.78f, 1f), Shader.TileMode.CLAMP,
        )
        loud = fading(tone.live, tone.liveEnd)
        quiet = fading(rest, rest)
    }

    override fun onDraw(canvas: Canvas) {
        // Stands still when animations are turned off on the phone.
        if (level > 0 && ValueAnimator.areAnimatorsEnabled()) {
            val now = SystemClock.uptimeMillis()
            if (now - last < 100) time += (now - last) / 1000f
            last = now
            postInvalidateOnAnimation()
        }
        val middle = getHeight() / 2f
        val size = min(width / 390f, getHeight() / 280f) * height
        paint.shader = if (level > 0) loud else quiet
        paint.alpha = 255
        if (size < 0.002f) return canvas.drawLine(0f, middle, width.toFloat(), middle, paint)
        val turn = 2 * PI.toFloat()
        val breath = 0.9f + 0.1f * cos(time * 0.5f)
        for (i in 0 until count) {
            val place = i / (count - 1f) * 2 - 1 // from -1 to 1 across the ribbon
            path.rewind()
            for (step in 0..steps) {
                val x = step / steps.toFloat()
                val wide = 92 * place * cos(turn * x * 1.05f + 0.5f + time * 0.35f)
                val swing = 58 * sin(turn * x * 1.5f + place * 1.15f - time * 0.55f)
                val y = middle + ends[step] * (wide + swing) * size * breath
                if (step == 0) path.moveTo(0f, y) else path.lineTo(x * width, y)
            }
            paint.alpha = ((0.95f - 0.6f * abs(place)) * 255).roundToInt()
            canvas.drawPath(path, paint)
        }
    }
}
