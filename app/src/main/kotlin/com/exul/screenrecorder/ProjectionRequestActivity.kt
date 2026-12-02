package com.exul.screenrecorder

import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.exul.screenrecorder.data.ConfigPreferences
import com.exul.screenrecorder.service.RecordingService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/**
 * Activity transparente sin UI — se lanza desde el Quick Settings tile
 * para solicitar el permiso de MediaProjection y arrancar la grabación.
 */
class ProjectionRequestActivity : ComponentActivity() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val projLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            scope.launch {
                val config = ConfigPreferences(applicationContext)
                    .configFlow.first()
                startForegroundService(
                    RecordingService.startIntent(
                        this@ProjectionRequestActivity,
                        result.resultCode,
                        result.data!!,
                        config,
                    )
                )
                finish()
            }
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Sin setContent — actividad invisible
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projLauncher.launch(mgr.createScreenCaptureIntent())
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
