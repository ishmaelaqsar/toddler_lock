package dev.aqsar.toddlerlock

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class LockTileService : TileService() {
    override fun onStartListening() {
        qsTile?.run {
            state = Tile.STATE_INACTIVE
            // With the service off, a tap opens the app in place of a lock, so the tile says why.
            subtitle = if (LockService.instance == null) getString(R.string.tile_service_off) else null
            updateTile()
        }
    }

    override fun onClick() {
        val service = LockService.instance
        log("Tile tap: service ${if (service != null) "on" else "off, open the app"}")
        if (service != null) {
            service.startShield()
            return
        }
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // API 34 refuses the Intent form for an app that targets it. API 33 has no PendingIntent form.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
