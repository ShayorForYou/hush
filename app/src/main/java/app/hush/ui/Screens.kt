package app.hush.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import app.hush.Mode
import kotlin.math.max

/** [showing] is what apps can see right now, [held] what Hush keeps hidden, [hides] what hiding should cover. */
data class HomeState(
    val hidden: Boolean, val showing: Set<Mode>, val held: Set<Mode>, val hides: Set<Mode>, val canAddTile: Boolean,
) {
    /** Whether hiding would change anything. */
    val canHide = showing.any { it in hides }

    /** How far the lines move: a small ripple for each setting that is left. */
    val level = if (!hidden && Mode.Developer in showing) 1f else 0.08f * showing.size

    /** Hiding debugging has a price, so it is said before. */
    val hint = if (Mode.Usb in hides || Mode.Wireless in hides) "Debugging turns off while hidden" else "Choose what to hide"
}

interface HomeActions {
    fun toggle()
    fun choose(mode: Mode)
    fun addTile()
    fun switchTheme(from: View)
}

/** A header at the top, controls at the bottom. The lines fill the room between. */
@SuppressLint("ViewConstructor")
abstract class Page(context: Context, protected val tone: Tone) : ScrollView(context) {
    protected val words = column()
    protected val header = FrameLayout(context).apply { addView(words) }
    protected val lines = QuietLines(context, tone, 36, 1f).apply { minimumHeight = dp(180) }
    protected val controls = column()
    protected val side: Int

    init {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        clipToPadding = false
        setBackgroundColor(tone.ground)
        // Not wider than is comfortable on a tablet or in landscape.
        side = max(0, (resources.displayMetrics.widthPixels - dp(480)) / 2)
        words.setPadding(side + dp(24), dp(28), side + dp(24), 0)
        controls.setPadding(side + dp(20), 0, side + dp(20), dp(4))
        addView(column().apply {
            addView(header)
            addView(lines, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(controls)
        })
    }

    fun follow(other: Page) = lines.follow(other.lines)

    protected fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    protected fun LinearLayout.add(view: View, top: Int = 0, width: Int = MATCH_PARENT) =
        addView(view, LinearLayout.LayoutParams(width, WRAP_CONTENT).apply { topMargin = dp(top) })
}

@SuppressLint("ViewConstructor")
class HomeScreen(context: Context, tone: Tone, private val actions: HomeActions) : Page(context, tone) {
    private val tiles = Mode.entries.associateWith { Tile(context, tone, it) }
    private val hint = Label(context, Type.Small, tone.soft)
    private val button = Pill(context, tone)
    private val add = Label(context, Type.Small, tone.soft, "Add to Quick Settings")
    private val largeText = resources.configuration.fontScale > 1.3f
    private var state: HomeState? = null

    init {
        val name = Label(context, Type.Name, tone.ink, "Hush").apply { heading() }
        header.addView(name, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        val sky = Sky(context, tone).apply { onPress { actions.switchTheme(it) } }
        header.addView(sky, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER_VERTICAL or Gravity.END).apply { marginEnd = side + dp(12) })
        header.minimumHeight = dp(64)
        lines.onPress { actions.toggle() }

        controls.add(hint.apply { gravity = Gravity.CENTER })
        val row = LinearLayout(context).apply { orientation = if (largeText) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        for ((mode, tile) in tiles) {
            tile.onPress { actions.choose(mode) }
            row.addView(tile, (if (largeText) LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT) else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)).apply {
                if (mode != Mode.entries.first()) if (largeText) topMargin = dp(6) else marginStart = dp(6)
            })
        }
        controls.add(row, top = 16)
        controls.gravity = Gravity.CENTER_HORIZONTAL
        button.minWidth = dp(184)
        button.onPress { actions.toggle() }
        controls.add(button, top = 28, width = WRAP_CONTENT)
        controls.add(add.apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            onPress { actions.addTile() }
        }, top = 4, width = WRAP_CONTENT)
    }

    fun show(new: HomeState) {
        if (new == state) return
        state = new
        lines.level = new.level
        hint.show(new.hint)
        for ((mode, tile) in tiles) tile.show(mode in new.hides, mode in new.showing, mode in new.held)
        val action = if (new.hidden) "Stop hiding" else "Hide"
        val can = new.hidden || new.canHide
        button.show(action, solid = !new.hidden)
        button.visibility = if (can) VISIBLE else INVISIBLE
        lines.isClickable = can
        lines.contentDescription = if (can) action else null
        add.visibility = if (new.canAddTile) VISIBLE else GONE
        controls.setPadding(controls.paddingLeft, 0, controls.paddingRight, dp(if (new.canAddTile) 4 else 28))
    }
}

/** Shown until the one permission has been granted over adb. */
@SuppressLint("ViewConstructor")
class SetupScreen(context: Context, tone: Tone, command: String, onCopy: () -> Unit) : Page(context, tone) {
    init {
        words.add(Label(context, Type.Headline, tone.ink, "One step left").apply { heading() })
        words.add(Label(context, Type.Small, tone.soft, "Connect this phone to a computer and run this there. You only do it once."), top = 6)
        lines.level = 0.13f
        // The line breaks are only for show; the button copies the command as one line.
        val shown = command.replace(" android", "\nandroid").replace("permission.", "permission.\n")
        controls.add(Label(context, Type.Small, tone.ink, shown).apply {
            typeface = Typeface.MONOSPACE
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(tone.fill)
                cornerRadius = dp(18).toFloat()
            }
        })
        controls.add(Pill(context, tone, "Copy the command").apply { onPress { onCopy() } }, top = 12)
        controls.setPadding(controls.paddingLeft, 0, controls.paddingRight, dp(16))
    }
}
