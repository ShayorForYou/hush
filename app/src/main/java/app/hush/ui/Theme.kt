package app.hush.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.view.View
import android.view.animation.PathInterpolator

enum class ThemeMode {
    Auto, Light, Dark;

    fun isDark(system: Boolean) = this == Dark || this == Auto && system

    companion object {
        /** Follows the phone until something else is chosen. */
        fun of(saved: String?) = entries.find { it.name == saved } ?: Auto
    }
}

/** Every colour in the app by its role. [live] is the only real one, and always means that apps can see something. */
class Tone(
    val dark: Boolean, val ground: Int, val ink: Int, val soft: Int, val hair: Int, val fill: Int, val live: Int,
    /** What [live] deepens into along the lines. */
    val liveEnd: Int,
    /** The same as [live], but readable as small text. */
    val liveText: Int,
) {
    companion object {
        private val Day = Tone(false, hex("F8F6F2"), hex("1D1B18"), hex("716C64"), hex("DDD8CF"), hex("ECE8E0"), hex("D8452A"), hex("B8325A"), hex("B5301C"))
        private val Night = Tone(true, hex("131211"), hex("F1EDE6"), hex("9D978D"), hex("35322E"), hex("252320"), hex("FF7352"), hex("E8567F"), hex("FF8468"))

        private fun hex(rgb: String) = Color.parseColor("#$rgb")

        fun of(dark: Boolean) = if (dark) Night else Day
    }
}

/** Lets go quickly and takes its time to settle. */
val Settle = PathInterpolator(0.3f, 0f, 0.1f, 1f)
val InOut = PathInterpolator(0.65f, 0f, 0.35f, 1f)

/** The old look, kept as a picture on top while the new one spreads from [x], [y] in a growing circle. */
class Fading(context: Context, private val old: Picture, private val x: Float, private val y: Float) : View(context) {
    private val hole = Path()
    var reach = 0f
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        hole.rewind()
        hole.addCircle(x, y, reach, Path.Direction.CW)
        canvas.clipOutPath(hole)
        canvas.drawPicture(old)
    }
}

fun stroke(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = width
}
