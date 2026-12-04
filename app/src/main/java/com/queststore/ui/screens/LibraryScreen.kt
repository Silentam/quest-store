package com.queststore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.queststore.R
import com.queststore.data.FileType
import com.queststore.device.DeviceActions
import com.queststore.ui.AppState
import com.queststore.ui.Format
import com.queststore.ui.LibraryFilter
import com.queststore.ui.LibraryItem
import com.queststore.ui.LibrarySort
import com.queststore.ui.MainViewModel
import com.queststore.ui.components.StatusBadge
import com.queststore.ui.components.VrButton
import com.queststore.ui.components.VrCard
import com.queststore.ui.components.VrOutlinedButton

@Composable
fun LibraryScreen(
    vm: MainViewModel,
    onOpenDetails: (String) -> Unit,
) {
    val context = LocalContext.current
    val library by vm.library.collectAsState()
    val query by vm.query.collectAsState()
    val filter by vm.filter.collectAsState()
    val sort by vm.sort.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val syncError by vm.syncError.collectAsState()

    var sortMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 18.dp),
    ) {
        // Верхняя панель поиска и синхронизации
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::setQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Поиск по названию или package ID…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.setQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Очистить")
                        }
                    }
                },
            )

            Box {
                VrOutlinedButton(onClick = { sortMenuOpen = true }) {
                    Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(sort.label)
                }
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                ) {
                    LibrarySort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                vm.setSort(option)
                                sortMenuOpen = false
                            },
                        )
                    }
                }
            }

            VrOutlinedButton(
                onClick = vm::refreshCatalog,
                enabled = !syncing,
            ) {
                if (syncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("Обновить")
            }
        }

        Spacer(Modifier.height(12.dp))

        // Фильтры с количеством приложений
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LibraryFilter.entries.forEach { f ->
                val count = library.counts[f] ?: 0
                FilterChip(
                    selected = filter == f,
                    onClick = { vm.setFilter(f) },
                    modifier = Modifier.height(42.dp),
                    label = {
                        Text(
                            text = "${f.label} ($count)",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                )
            }
        }

        if (syncError != null) {
            Spacer(Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Не удалось загрузить каталог: $syncError. Проверьте адрес сервера в Настройках.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (library.items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (syncing) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text("Загрузка каталога…", style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    Text(
                        text = if (query.isNotBlank() || filter != LibraryFilter.ALL) {
                            "По выбранному фильтру ничего не найдено"
                        } else {
                            "Каталог пуст. Укажите адрес catalog.json в разделе «Настройки» и нажмите «Обновить»."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 270.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(library.items, key = { it.app.packageName }) { item ->
                    AppGridCard(
                        item = item,
                        onClick = { onOpenDetails(item.app.packageName) },
                        onPrimaryAction = {
                            when (item.state) {
                                AppState.NOT_INSTALLED, AppState.UPDATE -> vm.install(item.app)
                                AppState.INSTALLED -> DeviceActions.launch(context, item.app.packageName)
                                AppState.IN_QUEUE -> vm.cancel(item.app.packageName)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppGridCard(
    item: LibraryItem,
    onClick: () -> Unit,
    onPrimaryAction: () -> Unit,
) {
    val app = item.app
    val hasObb = app.files.any { it.type == FileType.OBB || it.type == FileType.ARCHIVE }

    VrCard(onClick = onClick) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = app.iconUrl,
                    placeholder = painterResource(R.drawable.ic_placeholder),
                    error = painterResource(R.drawable.ic_placeholder),
                    fallback = painterResource(R.drawable.ic_placeholder),
                    contentDescription = app.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (hasObb) {
                        StatusBadge(
                            text = "APK+OBB",
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    when (item.state) {
                        AppState.INSTALLED -> StatusBadge(
                            text = "Установлено",
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        )
                        AppState.UPDATE -> StatusBadge(
                            text = "Обновление",
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                        else -> {}
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = buildString {
                        append("v${app.versionName}")
                        append(" • ")
                        append(Format.size(app.totalSize))
                        if (!app.category.isNullOrBlank()) {
                            append(" • ")
                            append(app.category)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val task = item.task
                if (item.state == AppState.IN_QUEUE && task != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { task.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = task.status.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                            Text(
                                text = "${(task.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        VrOutlinedButton(
                            onClick = onPrimaryAction,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Отменить")
                        }
                    }
                } else {
                    val (label, colors) = when (item.state) {
                        AppState.NOT_INSTALLED -> "Установить" to ButtonDefaults.buttonColors()
                        AppState.UPDATE -> "Обновить до v${app.versionName}" to ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                        AppState.INSTALLED -> "Открыть" to ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        )
                        AppState.IN_QUEUE -> "В очереди" to ButtonDefaults.buttonColors()
                    }
                    VrButton(
                        onClick = onPrimaryAction,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
