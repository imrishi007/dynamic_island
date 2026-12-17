package dev.rishi.island

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

// Quick Settings tile: turn the whole island on or off in one tap.
class IslandTile : TileService() {
    override fun onStartListening() {
        Hub.load(this)
        show()
    }

    override fun onClick() {
        Hub.setEnabled(this, !Hub.enabled)
        show()
    }

    private fun show() {
        qsTile?.apply {
            state = if (Hub.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
}
