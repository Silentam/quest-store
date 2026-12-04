package com.queststore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.queststore.device.DeviceActions
import com.queststore.device.DeviceInfo
import com.queststore.ui.Format
import com.queststore.ui.MainViewModel
import com.queststore.ui.components.VrButton
import com.queststore.ui.components.VrOutlinedButton
import kotlinx.coroutines.launch

/**
 * Настройки источника каталога, разрешений Quest 3S и кэша загрузок.
 */
@Composable
fun SettingsScreen(
    vm: MainViewModel,
    deviceInfo: DeviceInfo,
    canInstall: Boolean,
    hasAllFiles: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val catalog by vm.catalog.collectAsState()
    val syncing by vm.syncing.collectAsState()

    var url by remember { mutableStateOf(vm.settings.catalogUrl) }
    var token by remember { mutableStateOf(vm.settings.authToken) }
    var deleteAfterInstall by remember { mutableStateOf(vm.settings.deleteAfterInstall) }
    var cacheBytes by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        cacheBytes = vm.cacheSize()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = "Настройки",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        // 1. Источник каталога
        SettingsSection(title = "Сервер каталога") {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("URL файла catalog.json") },
                placeholder = { Text("https://example.com/catalog.json") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("Bearer-токен авторизации (необязательно)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Последняя синхронизация: ${Format.dateTime(catalog?.fetchedAt ?: 0L)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VrButton(
                    onClick = { vm.saveServer(url, token) },
                    enabled = !syncing && url.isNotBlank(),
                ) {
                    Text(if (syncing) "Синхронизация…" else "Сохранить и синхронизировать")
                }
            }
        }

        // 2. Разрешения Meta Quest 3S
        SettingsSection(title = "Разрешения на Meta Quest 3S") {
            PermissionRow(
                title = "Установка неизвестных приложений",
                subtitle = "Нужно для вызова системного установщика APK (PackageInstaller)",
                granted = canInstall,
                onGrant = { DeviceActions.openUnknownSourcesSettings(context) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            PermissionRow(
                title = "Доступ ко всем файлам (MANAGE_EXTERNAL_STORAGE)",
                subtitle = "Нужно для копирования кэша OBB в /sdcard/Android/obb/<package>",
                granted = hasAllFiles,
                onGrant = { DeviceActions.openAllFilesAccessSettings(context) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Уведомления о фоновой загрузке", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Позволяют видеть прогресс скачивания в шторке Quest",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                VrOutlinedButton(onClick = { DeviceActions.openNotificationSettings(context) }) {
                    Text("Открыть")
                }
            }
        }

        // 3. Память и кэш
        SettingsSection(title = "Память и временные файлы") {
            val used = (deviceInfo.storageTotal - deviceInfo.storageFree).coerceAtLeast(0L)
            val ratio = if (deviceInfo.storageTotal > 0) used.toFloat() / deviceInfo.storageTotal else 0f

            Text(
                text = "Память шлема: занято ${Format.size(used)} из ${Format.size(deviceInfo.storageTotal)} (свободно ${Format.size(deviceInfo.storageFree)})",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(
                progress = { ratio.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Удалять скачанные архивы и APK после установки", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Экономит место на шлеме сразу после успешной установки",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = deleteAfterInstall,
                    onCheckedChange = {
                        deleteAfterInstall = it
                        vm.settings.deleteAfterInstall = it
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Временные файлы загрузок: ${Format.size(cacheBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                VrOutlinedButton(
                    onClick = {
                        scope.launch {
                            vm.clearCache()
                            cacheBytes = vm.cacheSize()
                        }
                    },
                    enabled = cacheBytes > 0L,
                ) {
                    Text("Очистить кэш")
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onGrant: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
            )
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        VrOutlinedButton(onClick = onGrant) {
            Text(if (granted) "Выдано" else "Разрешить")
        }
    }
}
