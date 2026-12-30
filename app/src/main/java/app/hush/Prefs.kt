package app.hush

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) : SnapshotStore {
    private val prefs = context.getSharedPreferences("hush", Context.MODE_PRIVATE)

    var tileAdded: Boolean
        get() = prefs.getBoolean("tile_added", false)
        set(value) = prefs.edit { putBoolean("tile_added", value) }

    var theme: String?
        get() = prefs.getString("theme", null)
        set(value) = prefs.edit { putString("theme", value) }

    /** What to hide. Debugging is left alone unless chosen, because hiding it means turning it off. */
    var hides: Set<Mode>
        get() = prefs.getStringSet("hides", null)?.let { saved -> Mode.entries.filterTo(mutableSetOf()) { it.name in saved } } ?: setOf(Mode.Developer)
        set(value) = prefs.edit { putStringSet("hides", value.mapTo(mutableSetOf()) { it.name }) }

    /** The phone asks about notifications only once; after that it is up to its settings. */
    var askedAboutNotice: Boolean
        get() = prefs.getBoolean("asked_about_notice", false)
        set(value) = prefs.edit { putBoolean("asked_about_notice", value) }

    override fun load(): Set<String>? = prefs.getStringSet("snapshot", null)?.toSet()

    // Written to disk immediately: the settings change right after this returns.
    override fun save(keys: Set<String>) =
        check(prefs.edit().putStringSet("snapshot", keys).commit()) { "Could not save the current settings" }

    override fun clear() = check(prefs.edit().remove("snapshot").commit()) { "Could not forget the saved settings" }

    private inline fun SharedPreferences.edit(change: SharedPreferences.Editor.() -> Unit) = edit().apply(change).apply()
}
