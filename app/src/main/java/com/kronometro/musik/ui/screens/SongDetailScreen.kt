package com.kronometro.musik.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.data.offline.DownloadState
import com.kronometro.musik.ui.components.SongArtwork

@Composable
fun SongDetailScreen(
    song: SongEntity?,
    isCurrent: Boolean,
    downloadState: DownloadState?,
    onBack: () -> Unit,
    onPlay: (SongEntity) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onDownload: (SongEntity) -> Unit,
    onDeleteOffline: (Int) -> Unit,
    onAddToPlaylist: (SongEntity) -> Unit
) {
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Detalle de canción",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(16.dp))

        if (song == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Canción no encontrada en la biblioteca local.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        if (isWideScreen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SongHeaderSection(
                        song = song,
                        isCurrent = isCurrent,
                        downloadState = downloadState,
                        onPlay = { onPlay(song) },
                        onToggleFavorite = { onToggleFavorite(song.id) },
                        onDownload = { onDownload(song) },
                        onDeleteOffline = { onDeleteOffline(song.id) },
                        onAddToPlaylist = { onAddToPlaylist(song) }
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    SongMetadataCard(song = song)
                }
            }
        } else {
            SongHeaderSection(
                song = song,
                isCurrent = isCurrent,
                downloadState = downloadState,
                onPlay = { onPlay(song) },
                onToggleFavorite = { onToggleFavorite(song.id) },
                onDownload = { onDownload(song) },
                onDeleteOffline = { onDeleteOffline(song.id) },
                onAddToPlaylist = { onAddToPlaylist(song) }
            )
            Spacer(Modifier.height(20.dp))
            SongMetadataCard(song = song)
        }
    }
}

@Composable
private fun SongHeaderSection(
    song: SongEntity,
    isCurrent: Boolean,
    downloadState: DownloadState?,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onDeleteOffline: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SongArtwork(
            urlPortada = song.urlPortada,
            tienePortada = song.tienePortada,
            modifier = Modifier.size(200.dp),
            cornerRadius = 20.dp
        )

        Spacer(Modifier.height(16.dp))

        Text(
            text = song.titulo,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = song.artista,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isCurrent) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Reproduciendo ahora",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPlay,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Reproducir")
            }

            FilledTonalButton(
                onClick = onToggleFavorite,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = if (song.esFavorita) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = if (song.esFavorita) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onAddToPlaylist,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Añadir a playlist")
            }

            if (song.isDownloaded) {
                OutlinedButton(
                    onClick = onDeleteOffline,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Quitar offline")
                }
            } else {
                OutlinedButton(
                    onClick = onDownload,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.DownloadForOffline, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Descargar")
                }
            }
        }

        if (downloadState is DownloadState.Downloading) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { downloadState.progress },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SongMetadataCard(song: SongEntity) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Información técnica",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            DetailRow("ID en catálogo", "#${song.id}")
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            DetailRow("Archivo", song.archivoNombre)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            DetailRow("Formato", song.formato.uppercase())
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            val mb = song.tamanoBytes.toDouble() / (1024.0 * 1024.0)
            DetailRow("Tamaño", "%.2f MB".format(mb))
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            DetailRow(
                label = "Disponibilidad",
                value = if (song.isDownloaded) "Descargada offline" else "Streaming"
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value == "Descargada offline") {
                Icon(
                    Icons.Rounded.OfflinePin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
