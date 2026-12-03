package com.exul.screenrecorder.ui.v3.screens

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.codec.CodecProbeState
import com.exul.screenrecorder.codec.XiaomiCompat
import com.exul.screenrecorder.data.APVProfile
import com.exul.screenrecorder.data.AUDIO_BITRATE_OPTIONS
import com.exul.screenrecorder.data.AV1Profile
import com.exul.screenrecorder.data.AudioChannels
import com.exul.screenrecorder.data.AudioCodecOption
import com.exul.screenrecorder.data.AudioSourceOption
import com.exul.screenrecorder.data.BATTERY_THRESHOLD_OPTIONS
import com.exul.screenrecorder.data.COUNTDOWN_OPTIONS
import com.exul.screenrecorder.data.FPS_OPTIONS
import com.exul.screenrecorder.data.H264Profile
import com.exul.screenrecorder.data.H265Profile
import com.exul.screenrecorder.data.MAX_DURATION_OPTIONS
import com.exul.screenrecorder.data.MAX_SIZE_OPTIONS
import com.exul.screenrecorder.data.OutputFormat
import com.exul.screenrecorder.data.RecordingConfig
import com.exul.screenrecorder.data.Resolution
import com.exul.screenrecorder.data.SAMPLE_RATE_OPTIONS
import com.exul.screenrecorder.data.SupportLevel
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.data.VideoCodec
import com.exul.screenrecorder.ui.v3.components.HorizonAdvancedCodecSection
import com.exul.screenrecorder.ui.v3.components.HorizonBitrateCard
import com.exul.screenrecorder.ui.v3.components.HorizonConfigSection
import com.exul.screenrecorder.ui.v3.components.HorizonGlassCard
import com.exul.screenrecorder.ui.v3.components.HorizonSelectChip
import com.exul.screenrecorder.ui.v3.components.HorizonToggleRow
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette

/**
 * Hub de Configuración "Horizon Settings Hub 2026".
 * Organiza las opciones en 3 pestañas principales: Video, Audio y Grabación/App.
 */
@Composable
fun HorizonSettingsScreen(
    config: RecordingConfig,
    codecProbeState: CodecProbeState,
    onConfigChange: (RecordingConfig.() -> RecordingConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        "Video" to Icons.Default.Videocam,
        "Audio" to Icons.Default.Mic,
        "Grabación" to Icons.Default.Tune,
    )

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            tabs.forEachIndexed { i, (label, icon) ->
                Tab(
                    selected = selectedTab == i,
                    onClick = { selectedTab = i },
                    text = {
                        Text(
                            text = label,
                            fontWeight = if (selectedTab == i) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) }
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) },
            label = "horizon_settings_tab",
            modifier = Modifier.fillMaxSize(),
        ) { tab ->
            when (tab) {
                0 -> VideoTabContent(config, codecProbeState, onConfigChange)
                1 -> AudioTabContent(config, onConfigChange)
                2 -> RecordingTabContent(config, onConfigChange)
            }
        }
    }
}

@Composable
private fun VideoTabContent(
    config: RecordingConfig,
    codecProbeState: CodecProbeState,
    onConfigChange: (RecordingConfig.() -> RecordingConfig) -> Unit,
) {
    when (codecProbeState) {
        is CodecProbeState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                HorizonGlassCard {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text("Analizando codificadores por hardware...")
                    }
                }
            }
        }
        is CodecProbeState.Success -> {
            val caps = codecProbeState.capabilities
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Driver de Encoder Vendor
                if (caps.detectedEncoderVendor.isNotEmpty()) {
                    item {
                        HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeveloperBoard,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Driver del Encoder: ${caps.detectedEncoderVendor}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(HorizonPalette.SolarAmber)
                                        )
                                        Text("Soporte Parcial", style = MaterialTheme.typography.labelSmall, color = HorizonPalette.SolarAmber)
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                        )
                                        Text("No Compatible", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                // Códec de Video
                item {
                    HorizonConfigSection("Códec de Video", Icons.Default.Videocam) {
                        VideoCodec.entries.forEach { codec ->
                            val level = caps.videoCodecSupport[codec] ?: SupportLevel.UNSUPPORTED
                            HorizonSelectChip(
                                label = codec.label,
                                selected = config.videoCodec == codec,
                                supportLevel = level,
                            ) {
                                onConfigChange {
                                    val modeMap = caps.supportedBitrateModes[codec].orEmpty()
                                    val currentSupport = modeMap[bitrateMode] ?: SupportLevel.UNSUPPORTED
                                    val newMode = if (currentSupport != SupportLevel.UNSUPPORTED) bitrateMode
                                    else if ((modeMap[com.exul.screenrecorder.data.BitrateMode.VBR] ?: SupportLevel.UNSUPPORTED) != SupportLevel.UNSUPPORTED) com.exul.screenrecorder.data.BitrateMode.VBR
                                    else modeMap.entries.firstOrNull { it.value != SupportLevel.UNSUPPORTED }?.key ?: bitrateMode
                                    copy(videoCodec = codec, bitrateMode = newMode)
                                }
                            }
                        }
                    }
                }

                if (config.videoCodec == VideoCodec.APV) {
                    item {
                        HorizonGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            glowColor = HorizonPalette.SolarAmber,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = HorizonPalette.SolarAmber)
                                Text(
                                    text = "APV (Android 16+): Formato de edición profesional de ultra-alta fidelidad.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Resolución
                item {
                    HorizonConfigSection("Resolución de Pantalla") {
                        Resolution.entries.forEach { res ->
                            HorizonSelectChip(res.label, config.resolution == res) {
                                onConfigChange { copy(resolution = res) }
                            }
                        }
                    }
                }

                if (config.resolution == Resolution.CUSTOM) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = config.customWidth.toString(),
                                onValueChange = { v -> v.toIntOrNull()?.let { onConfigChange { copy(customWidth = it) } } },
                                label = { Text("Ancho (px)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small
                            )
                            OutlinedTextField(
                                value = config.customHeight.toString(),
                                onValueChange = { v -> v.toIntOrNull()?.let { onConfigChange { copy(customHeight = it) } } },
                                label = { Text("Alto (px)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small
                            )
                        }
                    }
                }

                // FPS
                item {
                    HorizonConfigSection("Fotogramas Por Segundo (FPS)") {
                        FPS_OPTIONS.forEach { fps ->
                            HorizonSelectChip("$fps FPS", config.fps == fps) {
                                onConfigChange { copy(fps = fps) }
                            }
                        }
                    }
                }

                // Bitrate Card
                item {
                    HorizonBitrateCard(config, onConfigChange)
                }

                // Perfiles por Códec
                if (config.videoCodec == VideoCodec.H264) {
                    item {
                        HorizonConfigSection("Perfil H.264") {
                            H264Profile.entries.forEach { p ->
                                HorizonSelectChip(
                                    label = p.label,
                                    selected = config.h264Profile == p,
                                    supportLevel = caps.h264ProfileSupport[p] ?: SupportLevel.UNSUPPORTED,
                                ) {
                                    onConfigChange { copy(h264Profile = p) }
                                }
                            }
                        }
                    }
                }

                if (config.videoCodec == VideoCodec.H265) {
                    item {
                        HorizonConfigSection("Perfil H.265") {
                            H265Profile.entries.forEach { p ->
                                HorizonSelectChip(
                                    label = p.label,
                                    selected = config.h265Profile == p,
                                    supportLevel = caps.h265ProfileSupport[p] ?: SupportLevel.UNSUPPORTED,
                                ) {
                                    onConfigChange { copy(h265Profile = p) }
                                }
                            }
                        }
                    }
                }

                if (config.videoCodec == VideoCodec.AV1) {
                    item {
                        HorizonConfigSection("Perfil AV1") {
                            AV1Profile.entries.forEach { p ->
                                HorizonSelectChip(
                                    label = p.label,
                                    selected = config.av1Profile == p,
                                    supportLevel = caps.av1ProfileSupport[p] ?: SupportLevel.UNSUPPORTED,
                                ) {
                                    onConfigChange { copy(av1Profile = p) }
                                }
                            }
                        }
                    }
                }

                if (config.videoCodec == VideoCodec.APV) {
                    item {
                        HorizonConfigSection("Perfil APV") {
                            APVProfile.entries.forEach { p ->
                                HorizonSelectChip(
                                    label = p.label,
                                    selected = config.apvProfile == p,
                                    supportLevel = caps.apvProfileSupport[p] ?: SupportLevel.UNSUPPORTED,
                                ) {
                                    onConfigChange { copy(apvProfile = p) }
                                }
                            }
                        }
                    }
                }

                // Sección Avanzada
                item {
                    HorizonAdvancedCodecSection(config, caps, onConfigChange)
                }

                // Frame rate variable
                item {
                    HorizonToggleRow(
                        title = "Frame Rate Variable (Pantalla Estática)",
                        subtitle = "Reduce el tamaño al capturar contenido estático",
                        checked = config.variableFps,
                        onToggle = { onConfigChange { copy(variableFps = it) } },
                    )
                }

                item { Spacer(Modifier.height(36.dp)) }
            }
        }
    }
}

@Composable
private fun AudioTabContent(
    config: RecordingConfig,
    onConfigChange: (RecordingConfig.() -> RecordingConfig) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Fuente de audio
        item {
            HorizonConfigSection("Fuente de Captura de Audio", Icons.Default.Mic) {
                AudioSourceOption.entries.forEach { src ->
                    HorizonSelectChip(
                        label = src.label,
                        subtitle = src.desc,
                        selected = config.audioSource == src,
                    ) {
                        onConfigChange { copy(audioSource = src) }
                    }
                }
            }
        }

        if (config.audioSource != AudioSourceOption.NONE) {
            // Códec de audio
            item {
                HorizonConfigSection("Códec de Audio") {
                    val compatible = config.outputFormat.compatibleAudioCodecs
                    compatible.forEach { codec ->
                        HorizonSelectChip(codec.label, config.audioCodec == codec) {
                            onConfigChange {
                                if (codec == AudioCodecOption.OPUS)
                                    copy(audioCodec = codec, sampleRate = 48000)
                                else
                                    copy(audioCodec = codec)
                            }
                        }
                    }
                }
            }

            // Bitrate de audio
            item {
                HorizonConfigSection("Bitrate de Audio") {
                    AUDIO_BITRATE_OPTIONS.forEach { (kbps, label) ->
                        HorizonSelectChip(label, config.audioBitrateKbps == kbps) {
                            onConfigChange { copy(audioBitrateKbps = kbps) }
                        }
                    }
                }
            }

            // Sample Rate
            if (config.audioCodec != AudioCodecOption.OPUS) {
                item {
                    HorizonConfigSection("Tasa de Muestreo (Sample Rate)") {
                        SAMPLE_RATE_OPTIONS.forEach { (hz, label) ->
                            HorizonSelectChip(label, config.sampleRate == hz) {
                                onConfigChange { copy(sampleRate = hz) }
                            }
                        }
                    }
                }
            }

            // Canales
            item {
                HorizonConfigSection("Canales de Audio") {
                    AudioChannels.entries.forEach { ch ->
                        HorizonSelectChip(ch.label, config.audioChannels == ch) {
                            onConfigChange { copy(audioChannels = ch) }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(36.dp)) }
    }
}

@Composable
private fun RecordingTabContent(
    config: RecordingConfig,
    onConfigChange: (RecordingConfig.() -> RecordingConfig) -> Unit,
) {
    val context = LocalContext.current

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(it, flags) }
            onConfigChange { copy(outputDirPath = it.toString()) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Tema de la app
        item {
            HorizonConfigSection("Tema de la Aplicación", Icons.Default.Palette) {
                ThemeMode.entries.forEach { mode ->
                    HorizonSelectChip(mode.label, config.themeMode == mode) {
                        onConfigChange { copy(themeMode = mode) }
                    }
                }
            }
        }

        // Formato de salida
        item {
            HorizonConfigSection("Formato de Salida de Video", Icons.Default.Storage) {
                OutputFormat.entries.forEach { fmt ->
                    HorizonSelectChip("${fmt.label} (.${fmt.ext})", config.outputFormat == fmt) {
                        onConfigChange {
                            val newCodec = if (audioCodec !in fmt.compatibleAudioCodecs)
                                fmt.compatibleAudioCodecs.first()
                            else audioCodec
                            val newRate = if (newCodec == AudioCodecOption.OPUS) 48000 else sampleRate
                            copy(outputFormat = fmt, audioCodec = newCodec, sampleRate = newRate)
                        }
                    }
                }
            }
        }

        // Carpeta de almacenamiento
        item {
            val displayFolder = formatFolderDisplay(config.outputDirPath)
            val isSafUri = config.outputDirPath.startsWith("content://")

            HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Directorio de Almacenamiento",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = displayFolder,
                        onValueChange = { if (!isSafUri) onConfigChange { copy(outputDirPath = it) } },
                        readOnly = isSafUri,
                        label = { Text("Carpeta de destino") },
                        placeholder = { Text("Predeterminado: Movies/ScreenRecorder") },
                        supportingText = {
                            Text(
                                if (config.outputDirPath.isBlank()) "Guardado directo vía MediaStore"
                                else if (isSafUri) "Carpeta SAF con permiso persistente"
                                else "Ruta local"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = {
                            Row {
                                if (config.outputDirPath.isNotBlank()) {
                                    IconButton(onClick = { onConfigChange { copy(outputDirPath = "") } }) {
                                        Icon(Icons.Default.Close, contentDescription = "Restablecer")
                                    }
                                }
                                IconButton(onClick = { folderPicker.launch(null) }) {
                                    Icon(Icons.Default.Folder, contentDescription = "Seleccionar carpeta")
                                }
                            }
                        },
                    )
                }
            }
        }

        // Nombre base de archivo
        item {
            HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = config.fileNameTemplate,
                    onValueChange = { onConfigChange { copy(fileNameTemplate = it) } },
                    label = { Text("Plantilla de Nombre de Archivo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                )
            }
        }

        // Cuenta atrás
        item {
            HorizonConfigSection("Cuenta Atrás Antes de Grabar", Icons.Default.Timer) {
                COUNTDOWN_OPTIONS.forEach { (sec, label) ->
                    HorizonSelectChip(label, config.countdownSec == sec) {
                        onConfigChange { copy(countdownSec = sec) }
                    }
                }
            }
        }

        // Duración máxima
        item {
            HorizonConfigSection("Límite de Duración Máxima") {
                MAX_DURATION_OPTIONS.forEach { (sec, label) ->
                    HorizonSelectChip(label, config.maxDurationSec == sec) {
                        onConfigChange { copy(maxDurationSec = sec) }
                    }
                }
            }
        }

        // Tamaño máximo
        item {
            HorizonConfigSection("Límite de Tamaño de Archivo") {
                MAX_SIZE_OPTIONS.forEach { (mb, label) ->
                    HorizonSelectChip(label, config.maxFileSizeMb == mb) {
                        onConfigChange { copy(maxFileSizeMb = mb) }
                    }
                }
            }
        }

        // Toggles de comportamiento
        item {
            HorizonToggleRow(
                title = "Detener al apagar la pantalla",
                checked = config.stopOnScreenOff,
                onToggle = { onConfigChange { copy(stopOnScreenOff = it) } },
            )
        }

        item {
            HorizonToggleRow(
                title = "Detener por batería baja",
                checked = config.stopOnLowBattery,
                onToggle = { onConfigChange { copy(stopOnLowBattery = it) } },
            )
        }

        if (config.stopOnLowBattery) {
            item {
                HorizonConfigSection("Umbral de Batería Baja") {
                    BATTERY_THRESHOLD_OPTIONS.forEach { pct ->
                        HorizonSelectChip("$pct%", config.lowBatteryThreshold == pct) {
                            onConfigChange { copy(lowBatteryThreshold = pct) }
                        }
                    }
                }
            }
        }

        item {
            HorizonToggleRow(
                title = "Panel de Telemetría en Vivo (HUD Desarrollador)",
                subtitle = "Muestra FPS, bitrate real, escritura en disco y temperatura",
                checked = config.showMetricsPanel,
                onToggle = { onConfigChange { copy(showMetricsPanel = it) } },
            )
        }

        // Aviso Xiaomi / HyperOS
        if (XiaomiCompat.isXiaomiDevice()) {
            item {
                HorizonGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    glowColor = HorizonPalette.SolarAmber,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Optimización Xiaomi / HyperOS / MIUI",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HorizonPalette.SolarAmber,
                        )
                        Text(
                            text = "Habilita 'Inicio Automático' y desactiva restricciones de batería para evitar cierres en segundo plano.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(onClick = { XiaomiCompat.openBestAvailable(context) }) {
                            Text("Abrir Ajustes de Energía Xiaomi")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(36.dp)) }
    }
}

private fun formatFolderDisplay(raw: String): String {
    if (!raw.startsWith("content://")) return raw
    return runCatching {
        val docId = DocumentsContract.getTreeDocumentId(Uri.parse(raw))
        val sub = docId.substringAfter(':', docId)
        sub.ifBlank { "Carpeta seleccionada" }
    }.getOrDefault("Carpeta seleccionada")
}

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Settings Screen Dark", showBackground = true)
@Composable
private fun HorizonSettingsScreenDarkPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.DARK) {
        HorizonSettingsScreen(
            config = RecordingConfig(),
            codecProbeState = com.exul.screenrecorder.codec.CodecProbeState.Loading,
            onConfigChange = {}
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Settings Screen Light", showBackground = true)
@Composable
private fun HorizonSettingsScreenLightPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.LIGHT) {
        HorizonSettingsScreen(
            config = RecordingConfig(),
            codecProbeState = com.exul.screenrecorder.codec.CodecProbeState.Loading,
            onConfigChange = {}
        )
    }
}
