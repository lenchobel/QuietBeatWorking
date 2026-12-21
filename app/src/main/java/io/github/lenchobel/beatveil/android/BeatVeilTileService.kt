package io.github.lenchobel.beatveil.android

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** A Quick Settings tile that pauses and resumes BeatVeil without opening the app. */
class BeatVeilTileService : TileService() {
    private var stopObserving: (() -> Unit)? = null

    override fun onStartListening() {
        super.onStartListening()
        BeatVeil.syncAccess(this)
        refresh()
        stopObserving = BeatVeil.settings.masterEnabled.observe { refresh() }
    }

    override fun onStopListening() {
        stopObserving?.invoke()
        stopObserving = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val settings = BeatVeil.settings
        settings.setMaster(!settings.masterEnabled.value)
        BeatVeil.syncAccess(this)
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = BeatVeil.settings.masterEnabled.value
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "BeatVeil"
        tile.subtitle = if (on) "Listening" else "Paused"
        tile.updateTile()
    }
}
