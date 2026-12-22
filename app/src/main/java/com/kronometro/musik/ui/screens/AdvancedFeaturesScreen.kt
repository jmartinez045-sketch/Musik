package com.kronometro.musik.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kronometro.musik.data.local.PlaylistEntity
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.sensors.SensorUiState
import kotlin.math.min

@Composable
fun AdvancedFeaturesScreen(
    songs: List<SongEntity>,
    playlists: List<PlaylistEntity>,
    sensorState: SensorUiState,
    onStartSensorPreview: () -> Unit,
    onStopSensorPreview: () -> Unit,
    onToggleShakeToSkip: (Boolean) -> Unit,
    onSimulateShake: () -> Unit
) {
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    DisposableEffect(sensorState.isShakeEnabled) {
        onStartSensorPreview()
        onDispose {
            if (!sensorState.isShakeEnabled) {
                onStopSensorPreview()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Estadísticas y Sensores",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KpiMiniCard(
                label = "Canciones",
                value = songs.size.toString(),
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            KpiMiniCard(
                label = "Favoritas",
                value = songs.count { it.esFavorita }.toString(),
                accent = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            KpiMiniCard(
                label = "Offline",
                value = songs.count { it.isDownloaded }.toString(),
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            KpiMiniCard(
                label = "Playlists",
                value = playlists.size.toString(),
                accent = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }

        if (isWideScreen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LibraryStatsChartCard(songs = songs, playlists = playlists)
                    FormatDonutChartCard(songs = songs)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AccelerometerCard(
                        sensorState = sensorState,
                        onToggleShakeToSkip = onToggleShakeToSkip,
                        onSimulateShake = onSimulateShake
                    )
                    TopArtistsCard(songs = songs)
                }
            }
        } else {
            LibraryStatsChartCard(songs = songs, playlists = playlists)
            FormatDonutChartCard(songs = songs)
            AccelerometerCard(
                sensorState = sensorState,
                onToggleShakeToSkip = onToggleShakeToSkip,
                onSimulateShake = onSimulateShake
            )
            TopArtistsCard(songs = songs)
        }
    }
}

@Composable
private fun LibraryStatsChartCard(
    songs: List<SongEntity>,
    playlists: List<PlaylistEntity>
) {
    val total = songs.size
    val favorites = songs.count { it.esFavorita }
    val downloaded = songs.count { it.isDownloaded }
    val playlistCount = playlists.size
    val maxVal = maxOf(total, favorites, downloaded, playlistCount, 1)

    val bars = listOf(
        Triple("Total canciones", total, MaterialTheme.colorScheme.primary),
        Triple("Favoritas", favorites, MaterialTheme.colorScheme.error),
        Triple("Descargadas offline", downloaded, MaterialTheme.colorScheme.secondary),
        Triple("Playlists", playlistCount, Color(0xFFFFB74D))
    )

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.BarChart, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Gráfico de biblioteca",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))

            bars.forEach { (label, count, color) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(label, style = MaterialTheme.typography.bodySmall)
                    Text(
                        count.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                val fraction = count.toFloat() / maxVal.toFloat()
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    drawRoundRect(
                        color = color.copy(alpha = 0.2f),
                        size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = color,
                        size = Size(width = size.width * fraction, height = size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun FormatDonutChartCard(songs: List<SongEntity>) {
    val grouped = songs.groupBy { it.formato.uppercase().ifBlank { "OTRO" } }
        .mapValues { it.value.size }
        .entries
        .sortedByDescending { it.value }

    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        Color(0xFFFFB74D),
        Color(0xFFFF6B7A),
        Color(0xFF81C784)
    )
    val total = songs.size.coerceAtLeast(1)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Distribución por formato de audio",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(14.dp))

            if (songs.isEmpty()) {
                Text(
                    text = "Sin canciones para graficar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Canvas(modifier = Modifier.size(120.dp)) {
                        var startAngle = -90f
                        val strokeWidth = 26f
                        val diameter = min(size.width, size.height) - strokeWidth
                        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

                        grouped.forEachIndexed { index, entry ->
                            val sweep = (entry.value.toFloat() / total.toFloat()) * 360f
                            drawArc(
                                color = palette[index % palette.size],
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                            )
                            startAngle += sweep
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        grouped.forEachIndexed { index, entry ->
                            val pct = (entry.value * 100) / total
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(palette[index % palette.size], CircleShape)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${entry.key}: ${entry.value} ($pct%)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopArtistsCard(songs: List<SongEntity>) {
    val topArtists = songs.groupBy { it.artista.ifBlank { "Desconocido" } }
        .mapValues { it.value.size }
        .entries
        .sortedByDescending { it.value }
        .take(5)
    val maxCount = (topArtists.firstOrNull()?.value ?: 1).coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.secondary

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Top artistas en tu catálogo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            if (topArtists.isEmpty()) {
                Text(
                    text = "Sin artistas disponibles.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                topArtists.forEach { (artist, count) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(artist, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "$count canciones",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val fraction = count.toFloat() / maxCount.toFloat()
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 8.dp)
                            .height(8.dp)
                    ) {
                        drawRoundRect(
                            color = barColor.copy(alpha = 0.2f),
                            size = size,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
                        )
                        drawRoundRect(
                            color = barColor,
                            size = Size(size.width * fraction, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccelerometerCard(
    sensorState: SensorUiState,
    onToggleShakeToSkip: (Boolean) -> Unit,
    onSimulateShake: () -> Unit
) {
    val gNormalized = (sensorState.gForce / 3.0f).coerceIn(0f, 1f)
    val gaugeColor = if (sensorState.gForce > 2.2f) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Sensors, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Sensor Acelerómetro",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Switch(
                    checked = sensorState.isShakeEnabled,
                    onCheckedChange = onToggleShakeToSkip,
                    enabled = sensorState.isSensorAvailable
                )
            }

            Text(
                text = if (sensorState.isSensorAvailable) {
                    "Activa «Shake-to-Skip» para pasar a la siguiente canción agitando el móvil."
                } else {
                    "Acelerómetro no disponible en este dispositivo."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "Ejes (m/s²): X=%.2f  Y=%.2f  Z=%.2f".format(sensorState.x, sensorState.y, sensorState.z),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "Fuerza G: %.2f G  •  Sacudidas detectadas: %d".format(sensorState.gForce, sensorState.shakeCount),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(8.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
            ) {
                drawRoundRect(
                    color = gaugeColor.copy(alpha = 0.2f),
                    size = size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
                )
                drawRoundRect(
                    color = gaugeColor,
                    size = Size(size.width * gNormalized, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
                )
            }

            Spacer(Modifier.height(12.dp))

            FilledTonalButton(
                onClick = onSimulateShake,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.Vibration, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Simular sacudida (Siguiente canción)")
            }
        }
    }
}

@Composable
private fun KpiMiniCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
