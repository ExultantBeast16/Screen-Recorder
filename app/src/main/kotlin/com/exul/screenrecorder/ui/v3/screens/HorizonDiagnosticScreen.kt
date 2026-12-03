package com.exul.screenrecorder.ui.v3.screens

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.codec.CapabilityDump
import com.exul.screenrecorder.codec.ChipDetector
import com.exul.screenrecorder.codec.EncoderCaps
import com.exul.screenrecorder.codec.Mime
import com.exul.screenrecorder.codec.XiaomiCompat
import com.exul.screenrecorder.ui.v3.components.HorizonGlassCard
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pantalla de Diagnóstico Técnico de Hardware y Motor de Códecs "Horizon Codec Engine 2026".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HorizonDiagnosticScreen(
    lastReport: String?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var dumpsList by remember { mutableStateOf<List<EncoderCaps>?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            dumpsList = CapabilityDump.dump()
        }
    }

    val dumps = dumpsList ?: emptyList()
    val chip = remember(dumps) {
        ChipDetector.refine(ChipDetector.detect(), dumps.filter { it.hardware }.map { it.name })
    }

    val hwEncoders = remember(dumps) { dumps.filter { it.hardware } }
    val swEncoders = remember(dumps) { dumps.filter { !it.hardware } }
    var showSoftwareEncoders by remember { mutableStateOf(false) }
    var selectedFilterMime by remember { mutableStateOf<String?>(null) }

    val filteredHwEncoders = remember(hwEncoders, selectedFilterMime) {
        if (selectedFilterMime == null) hwEncoders
        else hwEncoders.filter { it.mime.equals(selectedFilterMime, ignoreCase = true) }
    }

    val fullText = remember(dumps, chip, lastReport) {
        buildString {
            appendLine("=== INFORMACIÓN DE COMPATIBILIDAD HORIZON 2026 ===")
            appendLine("Chip / SoC: ${chip.describe()}")
            appendLine()
            if (!lastReport.isNullOrBlank()) {
                appendLine("=== ÚLTIMO INFORME DE SELECCIÓN DE ENCODER ===")
                appendLine(lastReport.trim())
                appendLine()
            }
            appendLine("=== ENCODERS HARDWARE/SOFTWARE REGISTRADOS (${dumps.size}) ===")
            dumps.forEach { e ->
                appendLine("${e.name} [${e.mime}] hw=${e.hardware} vendor=${e.vendor} surface=${e.surfaceInput}")
                appendLine("  perfiles=${e.profiles.joinToString()}")
                appendLine("  modos=${e.bitrateModes.joinToString()} rango=${formatBitrateRange(e.bitrateRange)}")
                appendLine("  max=${e.maxSize} align=${e.alignment} inst=${e.maxInstances} fps1080=${formatFps1080(e.achievableFps1080)}")
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Barra de Herramientas de Acciones Copiar / Compartir
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Motor HW & Diagnóstico",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualizar")
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(fullText))
                        Toast.makeText(context, "Informe de compatibilidad copiado", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copiar")
                    }
                    IconButton(onClick = {
                        val intent = Intent.createChooser(
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, fullText)
                            },
                            "Compartir diagnóstico",
                        )
                        context.startActivity(intent)
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Compartir")
                    }
                }
            }
        }

        // Ficha del Procesador / SoC
        item {
            HorizonGlassCard(
                modifier = Modifier.fillMaxWidth(),
                glowColor = HorizonPalette.QuantumCyan,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = HorizonPalette.DarkCyanContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Memory,
                                    contentDescription = null,
                                    tint = HorizonPalette.QuantumCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Procesador & Hardware",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${chip.socManufacturer} ${chip.socModel}".ifBlank { "Arquitectura ARM / x86" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = chip.family.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TechPropertyRow("SoC / Chipset", "${chip.socManufacturer} ${chip.socModel}".ifBlank { "N/D" })
                        TechPropertyRow("Placa / HW", "${chip.board} / ${chip.hardware}")
                        TechPropertyRow("Dispositivo", chip.brand.ifBlank { Build.BRAND } + " " + Build.MODEL)
                        TechPropertyRow("Sistema Android", "${Build.VERSION.RELEASE} (API ${chip.sdk})")
                    }
                }
            }
        }

        // Card Xiaomi / HyperOS
        if (XiaomiCompat.isXiaomiDevice()) {
            item {
                HorizonGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    glowColor = HorizonPalette.SolarAmber,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Optimización HyperOS / MIUI Detectada",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HorizonPalette.SolarAmber,
                        )
                        Text(
                            text = "Habilita Inicio automático y Batería sin restricciones para mantener el servicio activo.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        ElevatedButton(onClick = { XiaomiCompat.openBestAvailable(context) }) {
                            Text("Abrir Ajustes de Energía Xiaomi")
                        }
                    }
                }
            }
        }

        // Informe Live CodecCompat Probe
        item {
            HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Default.Assessment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Informe Live CodecCompat Probe",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (!lastReport.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = lastReport.trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Sin pruebas grabadas aún.",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Al pulsar 'Grabar', CodecCompat evaluará en vivo los codificadores de tu teléfono y registrará la selección técnica aquí.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onRefresh,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Actualizar Estado")
                            }
                        }
                    }
                }
            }
        }

        // Filtro y Matrix de Encoders por Hardware
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.DeveloperBoard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Encoders por Hardware (${hwEncoders.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedFilterMime == null,
                        onClick = { selectedFilterMime = null },
                        label = { Text("Todos (${hwEncoders.size})") }
                    )
                    listOf(Mime.AVC, Mime.HEVC, Mime.AV1, Mime.APV).forEach { mime ->
                        val count = hwEncoders.count { it.mime.equals(mime, ignoreCase = true) }
                        if (count > 0) {
                            val shortName = when (mime) {
                                Mime.AVC -> "H.264"
                                Mime.HEVC -> "H.265"
                                Mime.AV1 -> "AV1"
                                Mime.APV -> "APV"
                                else -> mime
                            }
                            FilterChip(
                                selected = selectedFilterMime == mime,
                                onClick = {
                                    selectedFilterMime = if (selectedFilterMime == mime) null else mime
                                },
                                label = { Text("$shortName ($count)") }
                            )
                        }
                    }
                }
            }
        }

        items(filteredHwEncoders, key = { "hw:${it.name}:${it.mime}" }) { e ->
            EncoderDumpCard(e)
        }

        // Encoders por Software Colapsables
        if (swEncoders.isNotEmpty()) {
            item {
                HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Encoders por Software (${swEncoders.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { showSoftwareEncoders = !showSoftwareEncoders }) {
                                Text(if (showSoftwareEncoders) "Ocultar" else "Mostrar")
                            }
                        }

                        AnimatedVisibility(visible = showSoftwareEncoders) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                swEncoders.forEach { e ->
                                    EncoderDumpCard(e)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(36.dp)) }
    }
}

@Composable
private fun TechPropertyRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EncoderDumpCard(e: EncoderCaps) {
    HorizonGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = e.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = {},
                    label = {
                        val shortMime = when (e.mime) {
                            Mime.AVC -> "H.264"
                            Mime.HEVC -> "H.265"
                            Mime.AV1 -> "AV1"
                            Mime.APV -> "APV"
                            else -> e.mime
                        }
                        Text(shortMime, fontWeight = FontWeight.Bold)
                    },
                    shape = CircleShape
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (e.hardware) {
                    TechBadgeChip("Acelerado HW", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                } else {
                    TechBadgeChip("Software", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (e.vendor) {
                    TechBadgeChip("Vendor Driver", HorizonPalette.DarkCyanContainer, HorizonPalette.OnCyanContainer)
                }
                if (e.surfaceInput) {
                    TechBadgeChip("Surface Input", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TechPropertyRow("Perfiles", e.profiles.joinToString().ifBlank { "N/D" })
                TechPropertyRow("Modos Bitrate", e.bitrateModes.joinToString().ifBlank { "N/D" })
                TechPropertyRow("Rango Bitrate", formatBitrateRange(e.bitrateRange))
                TechPropertyRow("Máx Resolución", e.maxSize)
                TechPropertyRow("Alineación / Instancias", "${e.alignment}  •  ${if (e.maxInstances > 0) "${e.maxInstances} inst." else "Ilimitado"}")
            }
        }
    }
}

@Composable
private fun TechBadgeChip(text: String, containerColor: Color, contentColor: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatBitrateRange(range: String): String = try {
    val clean = range.replace("[", "").replace("]", "").split(",")
    if (clean.size == 2) {
        val low = clean[0].trim().toLongOrNull() ?: 0L
        val high = clean[1].trim().toLongOrNull() ?: 0L
        "${formatKbps(low)} - ${formatKbps(high)}"
    } else range
} catch (_: Exception) { range }

private fun formatKbps(bps: Long) = when {
    bps < 1_000 -> "$bps bps"
    bps < 1_000_000 -> "${bps / 1_000} Kbps"
    else -> "%.1f Mbps".format(bps / 1_000_000f)
}

private fun formatFps1080(fps: String) = try {
    val clean = fps.replace("[", "").replace("]", "").split(",")
    if (clean.size == 2) "%.0f - %.0f fps".format(clean[0].trim().toDouble(), clean[1].trim().toDouble())
    else fps
} catch (_: Exception) { fps }

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Diagnostic Screen Dark", showBackground = true)
@Composable
private fun HorizonDiagnosticScreenDarkPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.DARK) {
        HorizonDiagnosticScreen(
            lastReport = "C2.qcom.avc.encoder seleccionado",
            onRefresh = {}
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Horizon Diagnostic Screen Light", showBackground = true)
@Composable
private fun HorizonDiagnosticScreenLightPreview() {
    com.exul.screenrecorder.ui.v3.theme.HorizonTheme(themeMode = com.exul.screenrecorder.data.ThemeMode.LIGHT) {
        HorizonDiagnosticScreen(
            lastReport = "C2.qcom.avc.encoder seleccionado",
            onRefresh = {}
        )
    }
}
