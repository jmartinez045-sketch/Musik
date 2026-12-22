package com.kronometro.musik.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.data.offline.DownloadState
import com.kronometro.musik.ui.SortOrder
import com.kronometro.musik.ui.components.SongRow

@Composable
fun LibraryScreen(
    songs: List<SongEntity>,
    currentSongId: Int?,
    downloads: Map<Int, DownloadState>,
    searchQuery: String,
    sortOrder: SortOrder,
    offlineOnly: Boolean,
    isRefreshing: Boolean,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortOrder) -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onRefresh: () -> Unit,
    onPlaySong: (SongEntity, List<SongEntity>) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onDownloadSong: (SongEntity) -> Unit,
    onCancelDownload: (Int) -> Unit,
    onDeleteOffline: (Int) -> Unit,
    onRequestAddToPlaylist: (SongEntity) -> Unit,
    onOpenSongDetail: (Int) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    Column(modifier = Modifier.fillMaxSize()) {
        if (isRefreshing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Buscar por título o artista...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = offlineOnly,
                        onClick = onToggleOfflineOnly,
                        label = { Text("Solo offline") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.OfflinePin,
                                contentDescription = null,
                                modifier = Modifier.padding(0.dp)
                            )
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { sortMenuExpanded = true },
                            label = { Text(sortOrder.label) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null) }
                        )
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        sortMenuExpanded = false
                                        onSortChange(order)
                                    }
                                )
                            }
                        }
                    }
                }

                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                }
            }

            val downloadedCount = remember(songs) { songs.count { it.isDownloaded } }
            Text(
                text = "${songs.size} canciones • $downloadedCount offline",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, start = 2.dp)
            )
        }

        if (songs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (offlineOnly) {
                            "No hay canciones descargadas offline."
                        } else if (searchQuery.isNotBlank()) {
                            "Sin resultados para «$searchQuery»."
                        } else {
                            "No hay canciones en la biblioteca."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sincronizar catálogo")
                    }
                }
            }
        } else if (isWideScreen) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 320.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                gridItems(songs, key = { it.id }) { song ->
                    SongRow(
                        song = song,
                        isCurrent = song.id == currentSongId,
                        downloadState = downloads[song.id],
                        onClick = { onPlaySong(song, songs) },
                        onToggleFavorite = { onToggleFavorite(song.id) },
                        onDownload = { onDownloadSong(song) },
                        onCancelDownload = { onCancelDownload(song.id) },
                        onDeleteOffline = { onDeleteOffline(song.id) },
                        onAddToPlaylist = { onRequestAddToPlaylist(song) },
                        onOpenDetail = { onOpenSongDetail(song.id) }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(songs, key = { it.id }) { song ->
                    SongRow(
                        song = song,
                        isCurrent = song.id == currentSongId,
                        downloadState = downloads[song.id],
                        onClick = { onPlaySong(song, songs) },
                        onToggleFavorite = { onToggleFavorite(song.id) },
                        onDownload = { onDownloadSong(song) },
                        onCancelDownload = { onCancelDownload(song.id) },
                        onDeleteOffline = { onDeleteOffline(song.id) },
                        onAddToPlaylist = { onRequestAddToPlaylist(song) },
                        onOpenDetail = { onOpenSongDetail(song.id) }
                    )
                }
            }
        }
    }
}
