package app.hush.ui

import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.text.LineBreaker
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import app.hush.Mode
import app.hush.R
import kotlin.math.roundToInt

fun View.dp(value: Number) = (value.toFloat() * resources.displayMetrics.density).roundToInt()

private fun View.sp(value: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value.toFloat(), resources.displayMetrics)

enum class Type(val size: Int, val line: Int, val weight: Int) { Headline(22, 29, 500), Button(15, 20, 500), Name(16, 22, 500), Body(14, 19, 500), Small(13, 18, 400), Tiny(12, 16, 400) }

@SuppressLint("ViewConstructor")
open class Label(context: Context, private val type: Type, color: Int, text: String = "") : TextView(context) {
    private var next = text

    init {
        typeface = resources.getFont(R.font.plus_jakarta_sans)
        fontVariationSettings = "'wght' ${type.weight}"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, type.size.toFloat())
        includeFontPadding = false
        setLineSpacing(sp(type.line) - paint.getFontMetricsInt(null), 1f)
        setTextColor(color)
        if (type == Type.Headline) breakStrategy = LineBreaker.BREAK_STRATEGY_BALANCED // never a single word on its own line
        this.text = text
    }

    val lineRoom get() = sp(type.line).roundToInt()

    /** Changes the words with a short fade. */
    fun show(words: String, color: Int = currentTextColor, fade: Boolean = true) {
        if (words == next && color == currentTextColor) return
        next = words
        animate().cancel()
        if (!isLaidOut || !fade) return set(words, color)
        animate().alpha(0f).setDuration(120).withEndAction {
            set(words, color)
            animate().alpha(1f).setDuration(200)
        }
    }

    private fun set(words: String, color: Int) {
        text = words
        setTextColor(color)
    }
}

/** Fades a little while pressed. Replaces ripples everywhere. */
fun View.onPress(action: (View) -> Unit) {
    setOnClickListener(action)
    fun fade(to: Float, time: Long) = ObjectAnimator.ofFloat(null, View.ALPHA, to).setDuration(time)
    stateListAnimator = StateListAnimator().apply {
        addState(intArrayOf(android.R.attr.state_pressed), fade(0.6f, 60))
        addState(intArrayOf(), fade(1f, 220))
    }
}

/** A round outline that can fill up. [progress] goes from 0 to 1. */
private class Shape(private val view: View, private val radius: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var running: ValueAnimator? = null
    private var target = -1f
    var progress = 0f
        private set

    fun move(to: Boolean, change: () -> Unit = {}) {
        val goal = if (to) 1f else 0f
        if (goal == target) return
        val first = target < 0
        target = goal
        running?.cancel()
        fun set(value: Float) {
            progress = value
            change()
            view.invalidate()
        }
        if (first) set(goal)
        else running = ValueAnimator.ofFloat(progress, goal).apply {
            duration = 300
            addUpdateListener { set(it.animatedValue as Float) }
            start()
        }
    }

    fun draw(canvas: Canvas, fill: Int, edge: Int, width: Float) {
        val half = width / 2
        paint.style = Paint.Style.FILL
        paint.color = fill
        canvas.drawRoundRect(0f, 0f, view.width.toFloat(), view.height.toFloat(), radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = edge
        canvas.drawRoundRect(half, half, view.width - half, view.height - half, radius - half, radius - half, paint)
    }
}

fun mix(from: Int, to: Int, part: Float): Int {
    fun of(channel: (Int) -> Int) = (channel(from) + (channel(to) - channel(from)) * part).roundToInt()
    return Color.argb(of(Color::alpha), of(Color::red), of(Color::green), of(Color::blue))
}

private fun clear(color: Int) = color and 0xFFFFFF

/** A wide pill: solid for the main action, only an outline for going back. */
@SuppressLint("ViewConstructor")
class Pill(context: Context, private val tone: Tone, text: String = "", solid: Boolean = true) : Label(context, Type.Button, tone.ink, text) {
    private val shape = Shape(this, dp(26).toFloat())

    init {
        gravity = Gravity.CENTER
        minimumHeight = dp(52)
        setPadding(dp(24), dp(10), dp(24), dp(10))
        show(text, solid)
    }

    fun show(words: String, solid: Boolean) {
        shape.move(solid) { invalidate() }
        show(words, if (solid) tone.ground else tone.ink, fade = false) // the button itself must not blink
    }

    override fun onDraw(canvas: Canvas) {
        shape.draw(canvas, mix(clear(tone.ink), tone.ink, shape.progress), mix(tone.hair, tone.ink, shape.progress), dp(1).toFloat())
        super.onDraw(canvas)
    }

    override fun getAccessibilityClassName() = "android.widget.Button"
}

/** One setting: softly filled when hiding includes it, with a line of its own that shows what apps see now. */
@SuppressLint("ViewConstructor")
class Tile(context: Context, private val tone: Tone, private val mode: Mode) : LinearLayout(context) {
    private val shape = Shape(this, dp(22).toFloat())
    private val lines = QuietLines(context, tone, 9, 0.8f)
    private val still = QuietLines(context, tone, 9, 0.8f, tone.hair)
    private val name = Label(context, Type.Body, tone.ink, mode.short)
    private val status = Label(context, Type.Tiny, tone.soft)
    private var chosen = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setWillNotDraw(false)
        setPadding(dp(12), dp(16), dp(12), dp(16))
        val ribbon = android.widget.FrameLayout(context).apply {
            addView(still)
            addView(lines)
        }
        addView(ribbon, LayoutParams(LayoutParams.MATCH_PARENT, dp(30)).apply { bottomMargin = dp(8) })
        for (label in arrayOf(name, status)) {
            label.maxLines = 1
            label.gravity = Gravity.CENTER
            addView(label, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    fun show(chosen: Boolean, visible: Boolean, held: Boolean) {
        this.chosen = chosen
        shape.move(chosen) { name.setTextColor(mix(tone.soft, tone.ink, shape.progress)) }
        lines.level = if (visible) 1f else 0f
        still.level = 0f
        lines.visibility = if (visible || held) VISIBLE else INVISIBLE
        still.visibility = if (visible || held) INVISIBLE else VISIBLE
        val word = if (visible) "Visible" else if (held) "Hidden" else "Off"
        status.show(word, if (visible) tone.liveText else tone.soft)
        val effect = if (mode == Mode.Developer) "keeps working while hidden" else "turns off while hidden"
        contentDescription = "Hide ${mode.title}. Now ${word.lowercase()}, $effect"
    }

    override fun onDraw(canvas: Canvas) {
        val fill = mix(clear(tone.fill), tone.fill, shape.progress)
        shape.draw(canvas, fill, fill, dp(1).toFloat())
    }

    override fun getAccessibilityClassName() = "android.widget.Switch"

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isCheckable = true
        @Suppress("DEPRECATION")
        info.isChecked = chosen
    }
}

/** A moon while it is light and a sun while it is dark: what a tap changes to. */
@SuppressLint("ViewConstructor")
class Sky(context: Context, private val tone: Tone) : View(context) {
    private val paint = stroke(dp(3) / 2f).apply {
        color = tone.ink
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val moon = Path()

    init {
        contentDescription = if (tone.dark) "Switch to light" else "Switch to dark"
    }

    override fun onDraw(canvas: Canvas) {
        val unit = resources.displayMetrics.density
        canvas.translate(width / 2f, height / 2f)
        if (tone.dark) {
            canvas.drawCircle(0f, 0f, 4.2f * unit, paint)
            repeat(8) {
                canvas.drawLine(0f, 7.6f * unit, 0f, 9.6f * unit, paint)
                canvas.rotate(45f)
            }
        } else {
            if (moon.isEmpty) {
                moon.addCircle(0f, 0f, 8.6f * unit, Path.Direction.CW)
                moon.op(Path().apply { addCircle(4.6f * unit, -3.6f * unit, 7.2f * unit, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            }
            canvas.drawPath(moon, paint)
        }
    }

    override fun getAccessibilityClassName() = "android.widget.Button"
}

fun View.heading() {
    if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
}
