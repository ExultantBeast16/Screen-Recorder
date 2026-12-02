package com.exul.screenrecorder.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

class PermissionCoordinator(private val context: Context) {

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasAudioPermission(): Boolean =
        hasPermission(Manifest.permission.RECORD_AUDIO)

    fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else true

    fun hasMediaVideoPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
        } else true

    fun needsOverlayPermission(countdownSec: Int): Boolean =
        countdownSec > 0 && !Settings.canDrawOverlays(context)
}
