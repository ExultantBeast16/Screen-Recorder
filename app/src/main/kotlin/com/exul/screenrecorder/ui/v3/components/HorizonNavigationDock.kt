package com.exul.screenrecorder.ui.v3.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.exul.screenrecorder.Screen
import com.exul.screenrecorder.data.ThemeMode
import com.exul.screenrecorder.ui.v3.theme.HorizonPalette
import com.exul.screenrecorder.ui.v3.theme.HorizonTheme

sealed class HorizonDockDestination(val screen: Screen, val label: String, val icon: ImageVector) {
    object Studio : HorizonDockDestination(Screen.MAIN, "Studio", Icons.Default.RadioButtonChecked)
    object SettingsHub : HorizonDockDestination(Screen.SETTINGS, "Ajustes", Icons.Default.Settings)
    object HardwareEngine : HorizonDockDestination(Screen.COMPATIBILITY, "Motor HW", Icons.Default.Memory)
}

val HORIZON_DOCK_DESTINATIONS = listOf(
    HorizonDockDestination.Studio,
    HorizonDockDestination.SettingsHub,
    HorizonDockDestination.HardwareEngine,
)

/**
 * Dock de navegación inferior flotante Horizon 2026 para pantallas compactas.
 */
@Composable
fun HorizonNavigationDock(
    currentScreen: Screen,
    isRecording: Boolean,
    onNavigateTo: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        tonalElevation = 10.dp,
    ) {
        HORIZON_DOCK_DESTINATIONS.forEach { dest ->
            val selected = currentScreen == dest.screen
            NavigationBarItem(
                selected = selected,
                onClick = { onNavigateTo(dest.screen) },
                icon = {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = if (dest.screen == Screen.MAIN && isRecording) HorizonPalette.DarkPlasmaContainer else MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = if (dest.screen == Screen.MAIN && isRecording) HorizonPalette.PlasmaRed else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            )
        }
    }
}

/**
 * Riel de navegación lateral Horizon 2026 para tablets, plegables y pantallas anchas.
 */
@Composable
fun HorizonNavigationRail(
    currentScreen: Screen,
    isRecording: Boolean,
    onNavigateTo: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRail(
        modifier = modifier.padding(vertical = 8.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
    ) {
        HORIZON_DOCK_DESTINATIONS.forEach { dest ->
            val selected = currentScreen == dest.screen
            NavigationRailItem(
                selected = selected,
                onClick = { onNavigateTo(dest.screen) },
                icon = {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = if (dest.screen == Screen.MAIN && isRecording) HorizonPalette.DarkPlasmaContainer else MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = if (dest.screen == Screen.MAIN && isRecording) HorizonPalette.PlasmaRed else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            )
        }
    }
}

@Preview(name = "Horizon Dock Dark", showBackground = true)
@Composable
private fun HorizonNavigationDockDarkPreview() {
    HorizonTheme(themeMode = ThemeMode.DARK) {
        HorizonNavigationDock(
            currentScreen = Screen.MAIN,
            isRecording = false,
            onNavigateTo = {}
        )
    }
}

@Preview(name = "Horizon Dock Light", showBackground = true)
@Composable
private fun HorizonNavigationDockLightPreview() {
    HorizonTheme(themeMode = ThemeMode.LIGHT) {
        HorizonNavigationDock(
            currentScreen = Screen.SETTINGS,
            isRecording = false,
            onNavigateTo = {}
        )
    }
}
