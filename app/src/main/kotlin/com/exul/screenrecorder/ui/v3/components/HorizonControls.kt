package com.exul.screenrecorder.ui.v3.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.data.BitrateMode
import com.exul.screenrecorder.data.IFRAME_OPTIONS
import com.exul.screenrecorder.data.RecordingConfig
import com.exul.screenrecorder.data.SupportLevel
import com.exul.screenrecorder.data.VIDEO_BITRATE_OPTIONS
import com.exul.screenrecorder.data.VideoCodecCapabilities
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette

/**
 * Chip de selección táctil Horizon 2026 con indicador de nivel de compatibilidad HW.
 */
@Composable
fun HorizonSelectChip(
    label: String,
    selected: Boolean,
    subtitle: String? = null,
    supportLevel: SupportLevel = SupportLevel.SUPPORTED,
    onClick: () -> Unit,
) {
    var showReasonDialog by remember { mutableStateOf(false) }
    val amber = HorizonPalette.SolarAmber

    val chipColors = when (supportLevel) {
        SupportLevel.PARTIAL -> FilterChipDefaults.filterChipColors(
            containerColor = amber.copy(alpha = 0.16f),
            labelColor = amber,
            iconColor = amber,
            selectedContainerColor = amber.copy(alpha = 0.38f),
            selectedLabelColor = amber,
            selectedLeadingIconColor = amber,
        )
        SupportLevel.UNSUPPORTED -> FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            labelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
            iconColor = MaterialTheme.colorScheme.error,
        )
        SupportLevel.SUPPORTED -> FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }

    FilterChip(
        selected = selected,
        onClick = {
            if (supportLevel == SupportLevel.PARTIAL || supportLevel == SupportLevel.UNSUPPORTED) {
                showReasonDialog = true
            } else {
                onClick()
            }
        },
        colors = chipColors,
        shape = CircleShape,
        label = {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                    when (supportLevel) {
                        SupportLevel.PARTIAL -> Icon(
                            Icons.Default.Info,
                            contentDescription = "Soporte parcial",
                            modifier = Modifier.size(14.dp),
                            tint = amber,
                        )
                        SupportLevel.UNSUPPORTED -> Icon(
                            Icons.Default.Warning,
                            contentDescription = "No compatible",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                        SupportLevel.SUPPORTED -> Unit
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
        } else null,
    )

    if (showReasonDialog) {
        val isUnsupported = supportLevel == SupportLevel.UNSUPPORTED
        AlertDialog(
            onDismissRequest = { showReasonDialog = false },
            icon = {
                Icon(
                    imageVector = if (isUnsupported) Icons.Default.Warning else Icons.Default.Info,
                    contentDescription = null,
                    tint = if (isUnsupported) MaterialTheme.colorScheme.error else amber,
                )
            },
            title = {
                Text(
                    text = if (isUnsupported) "Aviso de Incompatibilidad por Hardware" else "Compatibilidad Parcial Detectada"
                )
            },
            text = {
                Text(
                    text = if (isUnsupported)
                        "La opción \"$label\" no está soportada por el codificador hardware de tu dispositivo."
                    else
                        "La opción \"$label\" tiene soporte parcial en tu procesador. Podría recurrir a codificación por software."
                )
            },
            confirmButton = {
                if (!isUnsupported) {
                    TextButton(onClick = {
                        showReasonDialog = false
                        onClick()
                    }) {
                        Text("Forzar Selección")
                    }
                } else {
                    TextButton(onClick = { showReasonDialog = false }) {
                        Text("Entendido")
                    }
                }
            },
            dismissButton = {
                if (!isUnsupported) {
                    TextButton(onClick = { showReasonDialog = false }) {
                        Text("Cancelar")
                    }
                }
            }
        )
    }
}

/**
 * Sección envolvente con tarjeta de cristal para grupos de opciones.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HorizonConfigSection(
    title: String,
    icon: ImageVector? = null,
    subtitle: String? = null,
    content: @Composable FlowRowScope.() -> Unit,
) {
    HorizonGlassCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/**
 * Fila de switch de comportamiento Horizon 2026.
 */
@Composable
fun HorizonToggleRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    HorizonGlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onToggle(!checked) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (icon != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (checked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Switch(
                checked = checked,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                )
            )
        }
    }
}

/**
 * Tarjeta receptora de Bitrate con desplegable preset y campo personalizado.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HorizonBitrateCard(
    config: RecordingConfig,
    onConfigChange: (RecordingConfig.() -> RecordingConfig) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var showCustomField by rememberSaveable {
        mutableStateOf(
            config.videoBitrateKbps > 0 && VIDEO_BITRATE_OPTIONS.none { it.first == config.videoBitrateKbps }
        )
    }

    val matchingPreset = VIDEO_BITRATE_OPTIONS.firstOrNull { it.first == config.videoBitrateKbps }
    val displayLabel = when {
        showCustomField -> "Personalizado (${config.videoBitrateKbps} Kbps)"
        matchingPreset != null -> matchingPreset.second
        else -> "Automático"
    }

    HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Tasa de Bits (Bitrate de Video)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it }
            ) {
                OutlinedTextField(
                    value = displayLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Ajuste de Bitrate") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                )

                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    VIDEO_BITRATE_OPTIONS.forEach { (kbps, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                showCustomField = false
                                onConfigChange { copy(videoBitrateKbps = kbps) }
                                expanded = false
                            },
                            trailingIcon = if (!showCustomField && config.videoBitrateKbps == kbps) {
                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Personalizado (Kbps)...") },
                        onClick = {
                            showCustomField = true
                            expanded = false
                        },
                        trailingIcon = if (showCustomField) {
                            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            if (showCustomField) {
                var customInput by rememberSaveable {
                    mutableStateOf(if (config.videoBitrateKbps > 0) config.videoBitrateKbps.toString() else "")
                }
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { value ->
                        customInput = value.filter { it.isDigit() }
                        customInput.toIntOrNull()?.let { kbps ->
                            if (kbps > 0) onConfigChange { copy(videoBitrateKbps = kbps) }
                        }
                    },
                    label = { Text("Bitrate personalizado (Kbps)") },
                    placeholder = { Text("Ej: 8000") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = MaterialTheme.shapes.small
                )
            }
        }
    }
}

/**
 * Acordeón avanzado colapsable para BitrateMode e I-Frame.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HorizonAdvancedCodecSection(
    config: RecordingConfig,
    codecCaps: VideoCodecCapabilities,
    onConfigChange: (RecordingConfig.() -> RecordingConfig) -> Unit,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Ajustes Avanzados de Encoder",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Modo Bitrate (CBR, VBR, CQ) & Frecuencia I-Frame",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = { isExpanded = !isExpanded }) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Ocultar" else "Mostrar",
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = slideInVertically(initialOffsetY = { -it }) + expandVertically() + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Modo de Bitrate",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    val modeMap = codecCaps.supportedBitrateModes[config.videoCodec].orEmpty()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BitrateMode.entries.forEach { mode ->
                            val level = if (modeMap.isEmpty()) SupportLevel.SUPPORTED
                            else (modeMap[mode] ?: SupportLevel.UNSUPPORTED)
                            HorizonSelectChip(
                                label = mode.label,
                                selected = config.bitrateMode == mode,
                                supportLevel = level
                            ) {
                                onConfigChange { copy(bitrateMode = mode) }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = "Intervalo I-Frame (segundos)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IFRAME_OPTIONS.forEach { sec ->
                            HorizonSelectChip("${sec}s", config.iframeInterval == sec) {
                                onConfigChange { copy(iframeInterval = sec) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Controls Dark", showBackground = true)
@Composable
private fun HorizonControlsDarkPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.DARK) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizonSelectChip(label = "H.264 (AVC)", selected = true, onClick = {})
            HorizonToggleRow(title = "Detener al apagar pantalla", checked = true, onToggle = {})
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Controls Light", showBackground = true)
@Composable
private fun HorizonControlsLightPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.LIGHT) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizonSelectChip(label = "H.265 (HEVC)", selected = false, onClick = {})
            HorizonToggleRow(title = "Detener por batería baja", checked = false, onToggle = {})
        }
    }
}
