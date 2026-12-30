package app.hush

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

/**
 * Turns wireless debugging on and off. Android has its own tile for this, but deletes it when Quick Settings is opened
 * while Developer options looks off. This one stays.
 */
class WirelessTile : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        if (engine.canSwitchWireless) runCatching { engine.toggleWireless() }.onFailure { Log.e("Hush", "Could not change wireless debugging", it) }
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = engine.isWirelessOn
        tile.state = if (!engine.canSwitchWireless) Tile.STATE_UNAVAILABLE else if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = if (!engine.isReady) "Set up Hush first" else if (!engine.canSwitchWireless) "Off while hiding" else if (on) "On" else "Off"
        }
        tile.updateTile()
    }
}
