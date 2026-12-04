package com.queststore.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Установка APK через системный PackageInstaller (замена `adb install -r -g`).
 * Все APK задачи пишутся в одну сессию — так поддерживаются split-APK из XAPK/APKS.
 */
object ApkInstaller {

    const val ACTION_RESULT = "com.queststore.INSTALL_RESULT"

    private data class Result(val status: Int, val message: String?)

    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Result>>()
    private val waitingCallbacks = ConcurrentHashMap<Int, () -> Unit>()

    /**
     * Интент подтверждения установки от системы. MainActivity запускает его,
     * когда она на экране (из фона Android не даст открыть окно).
     */
    val pendingConfirmation = MutableStateFlow<Intent?>(null)

    suspend fun install(
        context: Context,
        apks: List<File>,
        packageName: String,
        onWaitingUser: () -> Unit,
    ) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            throw IllegalStateException(
                "Нет разрешения «Установка неизвестных приложений». Включите его в Настройках магазина."
            )
        }
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            setSize(apks.sumOf { it.length() })
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            if (Build.VERSION.SDK_INT >= 31) {
                // Обновления приложений, уже установленных этим магазином, пройдут без диалога.
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        val sessionId = withContext(Dispatchers.IO) { installer.createSession(params) }
        val deferred = CompletableDeferred<Result>()
        pending[sessionId] = deferred
        waitingCallbacks[sessionId] = onWaitingUser
        try {
            withContext(Dispatchers.IO) {
                installer.openSession(sessionId).use { session ->
                    apks.forEachIndexed { i, apk ->
                        session.openWrite("${i}_${apk.name}", 0, apk.length()).use { out ->
                            apk.inputStream().use { it.copyTo(out, 256 * 1024) }
                            session.fsync(out)
                        }
                    }
                    val intent = Intent(context, InstallResultReceiver::class.java)
                        .setAction(ACTION_RESULT)
                        .setPackage(context.packageName)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pi = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                    session.commit(pi.intentSender)
                }
            }
            val r = deferred.await()
            if (r.status != PackageInstaller.STATUS_SUCCESS) {
                throw IOException(describe(r.status, r.message))
            }
        } catch (e: CancellationException) {
            runCatching { installer.abandonSession(sessionId) }
            throw e
        } finally {
            pending.remove(sessionId)
            waitingCallbacks.remove(sessionId)
            pendingConfirmation.value = null
        }
    }

    /** Вызывается из InstallResultReceiver. */
    internal fun onResult(intent: Intent) {
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                pendingConfirmation.value = confirm
            }
            waitingCallbacks[sessionId]?.invoke()
            return
        }
        pending[sessionId]?.complete(
            Result(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        )
    }

    private fun describe(status: Int, message: String?): String {
        val base = when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> "Установка отменена пользователем"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Установка заблокирована системой"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "Конфликт с установленной версией (подпись или даунгрейд). Удалите старую версию"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK несовместим с устройством"
            PackageInstaller.STATUS_FAILURE_INVALID -> "Повреждённый или неверный APK"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Недостаточно места для установки"
            else -> "Ошибка установки"
        }
        return if (message.isNullOrBlank()) base else "$base: $message"
    }
}
