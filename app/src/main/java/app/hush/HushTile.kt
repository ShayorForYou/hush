package app.hush

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

/** Quick Settings button that turns hiding on and off. */
class HushTile : TileService() {
    override fun onTileAdded() { engine.prefs.tileAdded = true }

    override fun onTileRemoved() { engine.prefs.tileAdded = false }

    override fun onStartListening() = refresh()

    override fun onClick() {
        if (!engine.isReady) return openHush()
        runCatching { engine.toggle() }.onFailure { Log.e("Hush", "Could not change the settings", it) }
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        engine.note()
        val hidden = engine.isHidden
        tile.state = if (hidden) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = if (hidden) "Hiding" else if (!engine.canHide) "Nothing to hide" else "Not hiding"
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openHush() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
