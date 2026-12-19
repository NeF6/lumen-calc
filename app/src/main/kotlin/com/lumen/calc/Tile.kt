package com.lumen.calc

import android.content.Intent
import android.service.quicksettings.TileService

class LumenTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("tab", "notes")
        }
        startActivityAndCollapse(intent)
    }
}
