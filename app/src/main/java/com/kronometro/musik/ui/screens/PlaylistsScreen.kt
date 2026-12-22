package com.kronometro.musik.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kronometro.musik.data.local.PlaylistEntity
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.data.offline.DownloadState
import com.kronometro.musik.ui.components.SongRow

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    allSongs: List<SongEntity>,
    currentSongId: Int?,
    downloads: Map<Int, DownloadState>,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Int, String) -> Unit,
    onDeletePlaylist: (Int) -> Unit,
    onPlayPlaylist: (PlaylistEntity) -> Unit,
    onDownloadPlaylist: (PlaylistEntity) -> Unit,
    onPlaySong: (SongEntity, List<SongEntity>) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onDownloadSong: (SongEntity) -> Unit,
    onCancelDownload: (Int) -> Unit,
    onDeleteOffline: (Int) -> Unit,
    onRequestAddToPlaylist: (SongEntity) -> Unit,
    onRemoveSongFromPlaylist: (Int, Int) -> Unit
) {
    var selectedPlaylistId by remember { mutableStateOf<Int?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistEntity?>(null) }

    val selectedPlaylist = playlists.find { it.id == selectedPlaylistId }

    if (selectedPlaylist != null) {
        val songsById = remember(allSongs) { allSongs.associateBy { it.id } }
        val playlistSongs = remember(selectedPlaylist, songsById) {
            selectedPlaylist.cancionIds().mapNotNull { songsById[it] }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selectedPlaylistId = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedPlaylist.nombre,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${playlistSongs.size} canciones",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onPlayPlaylist(selectedPlaylist) },
                    enabled = playlistSongs.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Reproducir")
                }
                OutlinedButton(
                    onClick = { onDownloadPlaylist(selectedPlaylist) },
                    enabled = playlistSongs.any { !it.isDownloaded },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.DownloadForOffline, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Offline")
                }
            }

            if (playlistSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Esta playlist aún no tiene canciones.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(playlistSongs, key = { it.id }) { song ->
                        SongRow(
                            song = song,
                            isCurrent = song.id == currentSongId,
                            downloadState = downloads[song.id],
                            onClick = { onPlaySong(song, playlistSongs) },
                            onToggleFavorite = { onToggleFavorite(song.id) },
                            onDownload = { onDownloadSong(song) },
                            onCancelDownload = { onCancelDownload(song.id) },
                            onDeleteOffline = { onDeleteOffline(song.id) },
                            onAddToPlaylist = { onRequestAddToPlaylist(song) },
                            onRemoveFromPlaylist = if (!selectedPlaylist.esFavoritos) {
                                { onRemoveSongFromPlaylist(selectedPlaylist.id, song.id) }
                            } else null
                        )
                    }
                }
            }
        }
    } else {
        Scaffold(
            floatingActionButton = {
                FloatingActionButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nueva playlist")
                }
            }
        ) { innerPadding ->
            if (playlists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No tienes playlists todavía.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        var menuExpanded by remember { mutableStateOf(false) }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPlaylistId = playlist.id },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (playlist.esFavoritos) {
                                        Icons.Rounded.Favorite
                                    } else {
                                        Icons.AutoMirrored.Rounded.QueueMusic
                                    },
                                    contentDescription = null,
                                    tint = if (playlist.esFavoritos) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.nombre,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${playlist.totalCanciones} canciones",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(onClick = { onDownloadPlaylist(playlist) }) {
                                    Icon(
                                        Icons.Rounded.DownloadForOffline,
                                        contentDescription = "Descargar playlist"
                                    )
                                }

                                if (!playlist.esFavoritos) {
                                    Box {
                                        IconButton(onClick = { menuExpanded = true }) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones")
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Renombrar") },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    renameTarget = playlist
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Eliminar") },
                                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onDeletePlaylist(playlist.id)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "Nueva playlist",
            initialName = "",
            confirmLabel = "Crear",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                showCreateDialog = false
                onCreatePlaylist(name)
            }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "Renombrar playlist",
            initialName = target.nombre,
            confirmLabel = "Guardar",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                onRenamePlaylist(target.id, name)
            }
        )
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nombre") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
