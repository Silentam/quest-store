package com.queststore.device

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class InstalledApp(
    val packageName: String,
    val versionCode: Long,
    val versionName: String?,
)

/** Аналог adbService.getInstalledPackages() из ApprenticeVR, но через PackageManager. */
class InstalledAppsRepository(private val context: Context) {

    private val _apps = MutableStateFlow<Map<String, InstalledApp>>(emptyMap())
    val apps: StateFlow<Map<String, InstalledApp>> = _apps.asStateFlow()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val list: List<PackageInfo> = pm.getInstalledPackages(0)
        _apps.value = list.associate { info ->
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
            else @Suppress("DEPRECATION") info.versionCode.toLong()
            info.packageName to InstalledApp(info.packageName, code, info.versionName)
        }
    }
}
