package com.auroramotion.app.ui

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.auroramotion.app.AuroraApp
import com.auroramotion.app.R
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.EventOrigin

/**
 * Transparent trampoline Activity invoked by Android App Shortcut to play Fluid Aurora Orb
 * and finish immediately without keeping an activity in recents.
 */
class OrbShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as? AuroraApp
        val shown = app?.coordinator?.triggerOverlayEffect(
            EffectPayload(
                type = EffectType.FLUID_ORB,
                origin = EventOrigin.MANUAL_TRIGGER
            )
        ) ?: false
        if (!shown) {
            Toast.makeText(this, getString(R.string.overlay_permission_needed_short), Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
