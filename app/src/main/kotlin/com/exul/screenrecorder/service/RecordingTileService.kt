package com.exul.screenrecorder.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.exul.screenrecorder.ProjectionRequestActivity

class RecordingTileService : TileService() {

    private var receiverRegistered = false

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != RecordingService.ACTION_STATE_BROADCAST) return
            val kind = intent.getStringExtra(RecordingService.EXTRA_STATE_KIND)
            when (kind) {
                RecordingService.STATE_RECORDING -> updateTileState(true)
                RecordingService.STATE_IDLE,
                RecordingService.STATE_SAVING,
                RecordingService.STATE_SAVED,
                RecordingService.STATE_ERROR -> updateTileState(false)
            }
        }
    }

    override fun onStartListening() {
        updateTileState(RecordingService.isRecordingActive(this))
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                stateReceiver,
                IntentFilter(RecordingService.ACTION_STATE_BROADCAST),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }
    }

    override fun onStopListening() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(stateReceiver) }
            receiverRegistered = false
        }
    }

    private fun updateTileState(recording: Boolean) {
        qsTile?.apply {
            state = if (recording) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = if (recording) "Detener grabación" else "Grabar pantalla"
            updateTile()
        }
    }

    override fun onClick() {
        if (RecordingService.isRecordingActive(this)) {
            updateTileState(false)
            startService(RecordingService.stopIntent(this))
        } else {
            val intent = Intent(this, ProjectionRequestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(
                    PendingIntent.getActivity(
                        this, 100, intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            } else {
                startActivityLegacy(intent)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startActivityLegacy(intent: Intent) {
        startActivityAndCollapse(intent)
    }
}
