package app.quietbeat.android

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** A Quick Settings tile that pauses and resumes QuietBeat without opening the app. */
class QuietBeatTileService : TileService() {
    private var stopObserving: (() -> Unit)? = null

    override fun onStartListening() {
        super.onStartListening()
        refresh()
        stopObserving = QuietBeat.settings.masterEnabled.observe { refresh() }
    }

    override fun onStopListening() {
        stopObserving?.invoke()
        stopObserving = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val settings = QuietBeat.settings
        settings.setMaster(!settings.masterEnabled.value)
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = QuietBeat.settings.masterEnabled.value
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "QuietBeat"
        tile.subtitle = if (on) "Listening" else "Paused"
        tile.updateTile()
    }
}
