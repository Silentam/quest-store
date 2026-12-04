package com.queststore.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.queststore.R
import com.queststore.StoreApp
import com.queststore.data.TaskStatus
import com.queststore.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground-сервис, который последовательно обрабатывает очередь:
 * загрузка → проверка → распаковка → установка → OBB.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null
    @Volatile private var currentPkg: String? = null
    @Volatile private var currentJob: Job? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val app get() = application as StoreApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification("Quest Store", "Подготовка…", null),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        acquireLocks()
        scope.launch {
            while (isActive) {
                updateNotification()
                delay(1000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            intent.getStringExtra(EXTRA_PKG)?.let(::cancelTask)
        }
        ensureLoop()
        return START_NOT_STICKY
    }

    private fun cancelTask(pkg: String) {
        if (currentPkg == pkg) {
            currentJob?.cancel()
        } else {
            app.queue.update(pkg) {
                if (it.status.active) it.copy(status = TaskStatus.CANCELLED, speedBps = 0) else it
            }
        }
    }

    @Synchronized
    private fun ensureLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            while (true) {
                val task = app.queue.next() ?: break
                currentPkg = task.packageName
                val job = launch { app.pipeline.process(task) }
                currentJob = job
                job.join()
                currentJob = null
                currentPkg = null
            }
            withContext(Dispatchers.Main) {
                if (app.queue.hasQueued()) ensureLoop()
                else {
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
        super.onDestroy()
    }

    // ---------- уведомления ----------

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(title: String, text: String, progress: Int?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setProgress(100, progress ?: 0, progress == null)
            .build()
    }

    private fun updateNotification() {
        val task = currentPkg?.let { app.queue.get(it) } ?: return
        val queued = app.queue.tasks.value.count { it.status == TaskStatus.QUEUED }
        val text = buildString {
            if (task.status == TaskStatus.WAITING_USER) append("Откройте магазин, чтобы подтвердить установку")
            else {
                append(task.status.label)
                if (task.status == TaskStatus.DOWNLOADING) append(" • ${(task.progress * 100).toInt()}%")
            }
            if (queued > 0) append(" • ещё в очереди: $queued")
        }
        val p = when (task.status) {
            TaskStatus.DOWNLOADING, TaskStatus.EXTRACTING, TaskStatus.COPYING_OBB, TaskStatus.VERIFYING ->
                (task.progress * 100).toInt()
            else -> null
        }
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIF_ID, buildNotification(task.name, text, p))
        }
    }

    private fun acquireLocks() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "QuestStore:download").apply {
            setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L)
        }
        val wm = applicationContext.getSystemService(WifiManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_HIGH_PERF
        else WifiManager.WIFI_MODE_FULL
        wifiLock = wm?.createWifiLock(mode, "QuestStore:download")?.apply {
            setReferenceCounted(false); acquire()
        }
    }

    companion object {
        private const val CHANNEL_ID = "downloads"
        private const val NOTIF_ID = 1001
        private const val ACTION_CANCEL = "com.queststore.CANCEL"
        private const val EXTRA_PKG = "pkg"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }

        fun cancel(context: Context, pkg: String) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_PKG, pkg),
            )
        }
    }
}
