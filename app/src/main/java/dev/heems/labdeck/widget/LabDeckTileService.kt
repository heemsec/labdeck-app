package dev.heems.labdeck.widget

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import dev.heems.labdeck.MainActivity

/** Opens LabDeck. Wake and AdGuard actions stay out of this phase, so the tile makes no network call. */
class LabDeckTileService : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        val (state, subtitle) = tileLabel(permissionGranted = true, configured = true)
        tile.state = state
        tile.subtitle = subtitle
        tile.contentDescription = "HomeLab Deck, $subtitle"
        tile.updateTile()
    }

    override fun onClick() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            collapseWithPendingIntent(intent)
        } else {
            collapseWithIntent(intent)
        }
    }

    @RequiresApi(34)
    @SuppressLint("NewApi")
    private fun collapseWithPendingIntent(intent: Intent) {
        val pending = android.app.PendingIntent.getActivity(
            this,
            0,
            intent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        startActivityAndCollapse(pending)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun collapseWithIntent(intent: Intent) {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(intent)
    }
}
