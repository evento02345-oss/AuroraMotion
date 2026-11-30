package com.auroramotion.app.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.auroramotion.app.AuroraApp
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.EventOrigin

/**
 * Quick Settings Tile to summon the temporary Fluid Aurora Orb visual effect.
 * Visual ambient effect only — does NOT invoke any voice listener or AI assistant.
 */
class AuroraOrbTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { tile ->
            tile.state = Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val app = application as? AuroraApp ?: return
        app.coordinator.triggerOverlayEffect(
            EffectPayload(
                type = EffectType.FLUID_ORB,
                origin = EventOrigin.MANUAL_TRIGGER
            )
        )
    }
}
