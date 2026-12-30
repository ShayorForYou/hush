package app.hush

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.StatusBarManager
import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Picture
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.Toast
import app.hush.ui.Fading
import app.hush.ui.HomeActions
import app.hush.ui.HomeScreen
import app.hush.ui.HomeState
import app.hush.ui.InOut
import app.hush.ui.Page
import app.hush.ui.SetupScreen
import app.hush.ui.ThemeMode
import app.hush.ui.Tone
import kotlin.math.hypot
import kotlin.math.max

class MainActivity : Activity(), HomeActions {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private var page: Page? = null
    private var theme = ThemeMode.Auto
    private var dark = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Up to version 3.0 this was used for the chosen theme, but it also hides what the phone itself uses.
        if (Build.VERSION.SDK_INT >= 31) getSystemService(UiModeManager::class.java).setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
        theme = ThemeMode.of(engine.prefs.theme)
        dark = theme.isDark(isNight(resources.configuration))
        root = FrameLayout(this)
        setContentView(root)
        drawBehindBars()
        rebuild()
    }

    override fun onStart() {
        super.onStart()
        handler.post(follow)
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacksAndMessages(null)
    }

    /** Follows changes made from Quick Settings or the phone's own settings while this screen is showing. */
    private val follow = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 500)
        }
    }

    private fun refresh() {
        if (engine.isReady != page is HomeScreen) rebuild()
        val home = page as? HomeScreen ?: return
        engine.note()
        val state = HomeState(
            engine.isHidden, engine.showing, engine.held, engine.prefs.hides, Build.VERSION.SDK_INT >= 33 && !engine.prefs.tileAdded,
        )
        home.show(state)
        if (state.hidden) askAboutNotice()
    }

    /** Colours are fixed when a page is made, so another theme means another page. */
    private fun rebuild() {
        val tone = Tone.of(dark)
        val old = page
        val command = "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
        val new = if (engine.isReady) HomeScreen(this, tone, this) else SetupScreen(this, tone, command) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb command", command))
        }
        page = new
        if (old != null && old.javaClass == new.javaClass) {
            new.follow(old)
            new.scrollY = old.scrollY
        }
        root.removeAllViews()
        root.addView(new)
        root.setBackgroundColor(tone.ground)
        root.requestApplyInsets()
        lightBars(!dark)
        refresh()
    }

    // Home

    override fun toggle() = change { engine.toggle() }

    override fun choose(mode: Mode) = change { engine.choose(mode, mode !in engine.prefs.hides) }

    private fun change(action: () -> Unit) {
        runCatching(action).onFailure {
            Log.e("Hush", "Could not change the settings", it)
            Toast.makeText(this, "Couldn't change the settings", Toast.LENGTH_LONG).show()
        }
        root.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
        refresh()
    }

    override fun addTile() {
        if (Build.VERSION.SDK_INT < 33) return
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, HushTile::class.java), getString(R.string.app_name), Icon.createWithResource(this, R.drawable.ic_tile), mainExecutor,
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) engine.prefs.tileAdded = true
        }
    }

    /** Asked when there is something to show for the first time, once the lines have settled. */
    private fun askAboutNotice() {
        if (Build.VERSION.SDK_INT < 33 || engine.notice.isAllowed || engine.prefs.askedAboutNotice) return
        engine.prefs.askedAboutNotice = true
        root.postDelayed({ requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }, 1400)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) engine.announce()
    }

    // Theme

    /** Changes to the other look. When that is what the phone uses anyway, Hush goes back to following the phone. */
    override fun switchTheme(from: View) {
        val mode = if (isNight(resources.configuration) != dark) ThemeMode.Auto else if (dark) ThemeMode.Light else ThemeMode.Dark
        // Measured now, because the button is about to be replaced along with the page.
        val at = IntArray(2).also(from::getLocationInWindow)
        val x = at[0] + from.width / 2f
        val y = at[1] + from.height / 2f
        val before = Picture().also { page?.draw(it.beginRecording(root.width, root.height)); it.endRecording() }
        theme = mode
        engine.prefs.theme = mode.name
        dark = !dark
        rebuild()
        val cover = Fading(this, before, x, y)
        root.addView(cover)
        ValueAnimator.ofFloat(0f, hypot(max(x, root.width - x), max(y, root.height - y))).apply {
            duration = 700
            interpolator = InOut
            addUpdateListener {
                cover.reach = it.animatedValue as Float
                if (it.animatedFraction == 1f) root.post { root.removeView(cover) }
            }
            start()
        }
        // The launch screen comes before any of this runs, so Android has to know its colour.
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setSplashScreenTheme(
            when (mode) {
                ThemeMode.Light -> R.style.Theme_Hush_Day
                ThemeMode.Dark -> R.style.Theme_Hush_Night
                ThemeMode.Auto -> Resources.ID_NULL
            },
        )
    }

    /** Dark mode changes arrive here instead of restarting the screen. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val now = theme.isDark(isNight(newConfig))
        if (now == dark) return
        dark = now
        rebuild()
    }

    private fun isNight(config: Configuration) = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    // System bars

    @Suppress("DEPRECATION")
    private fun drawBehindBars() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                page?.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                page?.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
    }

    @SuppressLint("InlinedApi")
    @Suppress("DEPRECATION")
    private fun lightBars(light: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) both else 0, both)
        } else {
            val behind = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            val icons = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            window.decorView.systemUiVisibility = if (light) behind or icons else behind
        }
    }
}
