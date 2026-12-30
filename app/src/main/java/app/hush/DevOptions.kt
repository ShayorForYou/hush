package app.hush

interface SettingsStore {
    fun isOn(key: String): Boolean
    fun set(key: String, on: Boolean)
}

/** Remembers which settings were turned off. Must survive the process being killed. */
interface SnapshotStore {
    fun load(): Set<String>?
    fun save(keys: Set<String>)
    fun clear()
}

/**
 * Turns the developer settings off, and later turns back on only the ones that were on.
 *
 * Developer options is only a value that apps read: at 0 it looks off, while everything set inside it keeps working.
 * The two debugging settings are real switches, so hiding those also stops adb.
 */
class DevOptions(private val settings: SettingsStore, private val snapshots: SnapshotStore) {

    /** False if something Hush turned off has since been turned on again elsewhere. */
    val isHidden: Boolean get() = snapshots.load()?.none { settings.isOn(it) } ?: false

    fun hide(keys: List<String> = KEYS) {
        val on = keys.filterTo(mutableSetOf()) { settings.isOn(it) }
        if (on.isEmpty()) return
        // Saved before anything changes, so a crash halfway can still be undone.
        // An older record can remain if a setting was turned on elsewhere; what is on and stays on doesn't belong in it.
        snapshots.save(snapshots.load().orEmpty().filterNot { settings.isOn(it) }.toSet() + on)
        try {
            keys.reversed().filter { it in on }.forEach { settings.set(it, false) }
            check(keys.none { settings.isOn(it) }) { "The phone did not accept the change" }
        } catch (e: Exception) {
            runCatching { restore() }.onFailure(e::addSuppressed)
            throw e
        }
    }

    fun restore() {
        val saved = snapshots.load() ?: return
        KEYS.filter { it in saved }.forEach { settings.set(it, true) }
        snapshots.clear()
    }

    /** Turns a single setting back on; the others stay hidden. */
    fun reveal(key: String) {
        val saved = snapshots.load() ?: return
        if (key !in saved) return
        settings.set(key, true)
        if (saved.size == 1) snapshots.clear() else snapshots.save(saved - key)
    }

    companion object {
        val KEYS = Mode.entries.map { it.key }
    }
}
