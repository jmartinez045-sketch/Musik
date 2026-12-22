package com.kronometro.musik.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kronometro.musik.player.AudioSettingsUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    username: String,
    isAdmin: Boolean,
    isLocalMode: Boolean,
    totalSongs: Int,
    favoriteSongs: Int,
    downloadedSongs: Int,
    notificationsGranted: Boolean,
    onRequestNotifications: () -> Unit,
    onLogout: () -> Unit,
    state: AudioSettingsUiState,
    onRefreshDevices: () -> Unit,
    onSelectOutputDevice: (Int?) -> Unit,
    onToggleBassBoost: (Boolean) -> Unit,
    onBassBoostStrengthChange: (Int) -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onResetEqualizer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0. Perfil de usuario y permisos
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = username,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val roleText = when {
                            isAdmin -> "Administrador • Servidor remoto"
                            isLocalMode -> "Cuenta local (Room)"
                            else -> "Usuario • Servidor remoto"
                        }
                        Text(
                            text = roleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onLogout,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Salir")
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "$totalSongs canciones • $favoriteSongs favoritas • $downloadedSongs offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (notificationsGranted) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (notificationsGranted) {
                                "Permiso de notificaciones concedido"
                            } else {
                                "Notificaciones desactivadas"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!notificationsGranted) {
                        TextButton(onClick = onRequestNotifications) {
                            Text("Permitir")
                        }
                    }
                }
            }
        }

        // 1. Salida de audio
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speaker, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Salida de audio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onRefreshDevices) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar dispositivos")
                    }
                }

                Text(
                    text = "Elige por qué dispositivo quieres reproducir la música.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectOutputDevice(null) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = state.selectedOutputDeviceId == null,
                        onClick = { onSelectOutputDevice(null) }
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Automático (Sistema)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Usa el dispositivo predeterminado de Android",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                state.outputDevices.forEach { device ->
                    val icon = when (device.typeLabel) {
                        "Bluetooth" -> Icons.Rounded.BluetoothAudio
                        "Cable", "USB" -> Icons.Rounded.Headphones
                        else -> Icons.Rounded.Speaker
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectOutputDevice(device.id) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = state.selectedOutputDeviceId == device.id,
                            onClick = { onSelectOutputDevice(device.id) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(device.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                device.typeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Bass Boost
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bass Boost (Graves)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.bassBoostSupported) {
                                "Intensidad: ${(state.bassBoostStrength / 10f).roundToInt()}%"
                            } else {
                                "Reproduce una canción para habilitar los efectos"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.bassBoostEnabled,
                        onCheckedChange = onToggleBassBoost,
                        enabled = state.bassBoostSupported
                    )
                }

                if (state.bassBoostSupported) {
                    Spacer(Modifier.height(8.dp))
                    Slider(
                        value = state.bassBoostStrength.toFloat(),
                        onValueChange = { onBassBoostStrengthChange(it.roundToInt()) },
                        valueRange = 0f..1000f,
                        enabled = state.bassBoostEnabled
                    )
                }
            }
        }

        // 3. Ecualizador (Bajos, Medios y Altos)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Ecualizador",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (state.eqSupported) {
                                    "Ajusta graves, medios y altos"
                                } else {
                                    "Reproduce una canción para activar el ecualizador"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = state.eqEnabled,
                        onCheckedChange = onToggleEqualizer,
                        enabled = state.eqSupported
                    )
                }

                if (state.eqSupported && state.presets.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.presets.forEachIndexed { idx, name ->
                            FilterChip(
                                selected = state.selectedPresetIndex == idx,
                                onClick = { onSelectPreset(idx) },
                                enabled = state.eqEnabled,
                                label = { Text(name) }
                            )
                        }
                    }
                }

                if (state.eqSupported && state.bands.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    state.bands.forEach { band ->
                        val freqText = if (band.centerFreqHz >= 1000) {
                            "%.1f kHz".format(band.centerFreqHz / 1000f)
                        } else {
                            "${band.centerFreqHz} Hz"
                        }
                        val dbText = "%+.1f dB".format(band.currentLevelMb / 100f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = freqText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = dbText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Slider(
                            value = band.currentLevelMb.toFloat(),
                            onValueChange = { onBandLevelChange(band.index, it.roundToInt()) },
                            valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                            enabled = state.eqEnabled
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onResetEqualizer, enabled = state.eqEnabled) {
                            Text("Restablecer bandas")
                        }
                    }
                }
            }
        }
    }
}
