package app.hush

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

private class GlobalSettings(private val resolver: ContentResolver) : SettingsStore {
    override fun isOn(key: String) = Settings.Global.getInt(resolver, key, 0) != 0
    override fun set(key: String, on: Boolean) {
        Settings.Global.putInt(resolver, key, if (on) 1 else 0)
    }
}

/** The one place that changes settings, shared by the app, the notification and the Quick Settings tiles. */
class Engine(private val context: Context) {
    val prefs = Prefs(context)
    val notice = Notice(context)
    private val settings: SettingsStore = GlobalSettings(context.contentResolver)
    private val devOptions = DevOptions(settings, prefs)

    val isHidden: Boolean get() = devOptions.isHidden

    val isWirelessOn: Boolean get() = settings.isOn(Mode.Wireless.key)

    /** Not while it is hidden: turning it on would show it again. */
    val canSwitchWireless: Boolean get() = isReady && (!isHidden || Mode.Wireless !in prefs.hides)

    @Synchronized
    fun toggleWireless() = settings.set(Mode.Wireless.key, !isWirelessOn)

    /** The settings apps can see right now. */
    val showing: Set<Mode> get() = Mode.entries.filterTo(mutableSetOf()) { settings.isOn(it.key) }

    /** Whether hiding would change anything. */
    val canHide: Boolean get() = showing.any { it in prefs.hides }

    /** Granted once over adb. */
    val isReady: Boolean
        get() = context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun toggle() = change { if (isHidden) devOptions.restore() else devOptions.hide(Mode.entries.filter { it in prefs.hides }.map { it.key }) }

    @Synchronized
    fun stop() = change { if (isHidden) devOptions.restore() }

    /** Chooses whether hiding includes [mode]. While hiding is on, it takes effect right away. */
    @Synchronized
    fun choose(mode: Mode, hide: Boolean) = change {
        if (isHidden) if (hide) devOptions.hide(listOf(mode.key)) else devOptions.reveal(mode.key)
        prefs.hides = if (hide) prefs.hides + mode else prefs.hides - mode
    }

    /** Shows [mode] again. If it is the last one, hiding simply stops, so there is still something to hide next time. */
    @Synchronized
    fun show(mode: Mode) = if (held == setOf(mode)) stop() else choose(mode, hide = false)

    /** The settings Hush keeps hidden right now. */
    val held: Set<Mode> get() = Mode.entries.filterTo(mutableSetOf()) { it.key in prefs.load().orEmpty() }

    private fun change(action: () -> Unit) = try {
        action()
    } finally {
        announce()
    }

    /** Puts up the notification, or takes it down when hiding is off. */
    fun announce() {
        announced = isHidden
        if (announced) notice.show(showing, held) else notice.clear()
    }

    private var announced = true

    /** Takes the notification down when hiding was ended somewhere else. */
    fun note() {
        if (announced && !isHidden) announce()
    }
}
