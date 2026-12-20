package com.example.igtofb

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class WifiModeTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val next = !UserConfig.isWifiOnly(this)
        UserConfig.save(
            this,
            UserConfig.getPageId(this),
            UserConfig.getPageToken(this),
            UserConfig.getGroqKey(this),
            next,
            UserConfig.getCaptionLang(this)
        )
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val wifiOnly = UserConfig.isWifiOnly(this)
        tile.state = if (wifiOnly) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (wifiOnly) "IG2FB: Wi-Fi" else "IG2FB: Any Net"
        tile.updateTile()
    }
}
