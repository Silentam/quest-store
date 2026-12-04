package com.queststore.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.queststore.data.TaskStatus
import com.queststore.device.DeviceActions
import com.queststore.device.DeviceInfo
import com.queststore.ui.Format
import com.queststore.ui.MainViewModel
import com.queststore.ui.components.VrOutlinedButton
import kotlinx.coroutines.delay

enum class NavTab(val label: String, val icon: ImageVector) {
    LIBRARY("Магазин", Icons.Default.Apps),
    DOWNLOADS("Загрузки", Icons.Default.Download),
    SETTINGS("Настройки", Icons.Default.Settings),
}

@Composable
fun MainScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val tasks by vm.tasks.collectAsState()
    val library by vm.library.collectAsState()
    val catalog by vm.catalog.collectAsState()

    var currentTab by remember { mutableStateOf(NavTab.LIBRARY) }
    var selectedPkg by remember { mutableStateOf<String?>(null) }

    var deviceInfo by remember { mutableStateOf(DeviceActions.info(context)) }
    var canInstall by remember { mutableStateOf(DeviceActions.canInstallPackages(context)) }
    var hasAllFiles by remember { mutableStateOf(DeviceActions.hasAllFilesAccess()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                deviceInfo = DeviceActions.info(context)
                canInstall = DeviceActions.canInstallPackages(context)
                hasAllFiles = DeviceActions.hasAllFilesAccess()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            deviceInfo = DeviceActions.info(context)
        }
    }

    val activeDownloads = tasks.count { it.status.active }
    val waitingConfirm = tasks.firstOrNull { it.status == TaskStatus.WAITING_USER }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            SideNavBar(
                title = catalog?.title ?: "Quest Store",
                currentTab = currentTab,
                activeDownloads = activeDownloads,
                deviceInfo = deviceInfo,
                onSelectTab = { currentTab = it },
            )

            VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Column(modifier = Modifier.fillMaxSize()) {
                if (!canInstall || !hasAllFiles) {
                    PermissionsBanner(
                        canInstall = canInstall,
                        hasAllFiles = hasAllFiles,
                        onOpenSettings = { currentTab = NavTab.SETTINGS },
                    )
                }

                if (waitingConfirm != null) {
                    WaitingUserBanner(appName = waitingConfirm.name)
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (currentTab) {
                        NavTab.LIBRARY -> LibraryScreen(
                            vm = vm,
                            onOpenDetails = { selectedPkg = it },
                        )
                        NavTab.DOWNLOADS -> DownloadsScreen(
                            vm = vm,
                            onOpenDetails = { selectedPkg = it },
                        )
                        NavTab.SETTINGS -> SettingsScreen(
                            vm = vm,
                            deviceInfo = deviceInfo,
                            canInstall = canInstall,
                            hasAllFiles = hasAllFiles,
                        )
                    }
                }
            }
        }
    }

    val selectedItem = selectedPkg?.let { pkg ->
        library.items.firstOrNull { it.app.packageName == pkg }
    }
    if (selectedItem != null) {
        AppDetailsDialog(
            item = selectedItem,
            onDismiss = { selectedPkg = null },
            onInstall = { vm.install(selectedItem.app) },
            onCancel = { vm.cancel(selectedItem.app.packageName) },
            onOpen = { DeviceActions.launch(context, selectedItem.app.packageName) },
            onUninstall = { DeviceActions.uninstall(context, selectedItem.app.packageName) },
        )
    }
}

@Composable
private fun SideNavBar(
    title: String,
    currentTab: NavTab,
    activeDownloads: Int,
    deviceInfo: DeviceInfo,
    onSelectTab: (NavTab) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(230.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )

            Spacer(Modifier.height(4.dp))

            NavTab.entries.forEach { tab ->
                SideNavItem(
                    tab = tab,
                    selected = currentTab == tab,
                    badgeCount = if (tab == NavTab.DOWNLOADS) activeDownloads else 0,
                    onClick = { onSelectTab(tab) },
                )
            }
        }

        // Информация о шлеме внизу панели (аналог DeviceList из ApprenticeVR)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = deviceInfo.model,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (deviceInfo.charging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = if (deviceInfo.batteryPercent >= 0) {
                            "${deviceInfo.batteryPercent}%" + if (deviceInfo.charging) " (зарядка)" else ""
                        } else "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Свободно ${Format.size(deviceInfo.storageFree)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SideNavItem(
    tab: NavTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val bg = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        color = bg,
        contentColor = contentColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .hoverable(interactionSource),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge { Text(badgeCount.toString()) }
                    }
                },
            ) {
                Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(24.dp))
            }
            Text(
                text = tab.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun PermissionsBanner(
    canInstall: Boolean,
    hasAllFiles: Boolean,
    onOpenSettings: () -> Unit,
) {
    val missing = buildList {
        if (!canInstall) add("установка APK")
        if (!hasAllFiles) add("доступ к памяти для OBB")
    }.joinToString(", ")

    Surface(
        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    text = "Нужны разрешения ($missing) для полноценной работы установщика.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.width(12.dp))
            VrOutlinedButton(onClick = onOpenSettings) {
                Text("Настроить")
            }
        }
    }
}

@Composable
private fun WaitingUserBanner(appName: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Подтвердите установку «$appName» в системном диалоге Quest.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
