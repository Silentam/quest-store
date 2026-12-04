package com.queststore.install

import android.content.Context
import android.os.StatFs
import com.queststore.data.DownloadTask
import com.queststore.data.FileType
import com.queststore.data.SettingsStore
import com.queststore.data.TaskStatus
import com.queststore.device.InstalledAppsRepository
import com.queststore.download.DownloadQueue
import com.queststore.download.Downloader
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException

/**
 * Полный цикл установки одной задачи
 * (аналог downloadProcessor → extractionProcessor → installationProcessor из ApprenticeVR).
 */
class InstallPipeline(
    private val context: Context,
    private val queue: DownloadQueue,
    private val settings: SettingsStore,
    private val installed: InstalledAppsRepository,
) {
    private val baseDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")

    fun workDir(pkg: String, versionCode: Long) = File(baseDir, "$pkg/$versionCode")

    fun deleteFiles(pkg: String) {
        File(baseDir, pkg).deleteRecursively()
    }

    fun cacheSize(): Long = baseDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    fun clearCache(keep: Set<String>) {
        baseDir.listFiles()?.filter { it.name !in keep }?.forEach { it.deleteRecursively() }
    }

    suspend fun process(task: DownloadTask) {
        val pkg = task.packageName
        val dir = workDir(pkg, task.versionCode)
        fun set(status: TaskStatus, progress: Float = 0f) =
            queue.update(pkg) { it.copy(status = status, progress = progress, speedBps = 0, error = null) }

        try {
            dir.mkdirs()
            checkFreeSpace(dir, task)

            // 1. Загрузка
            val total = task.files.sumOf { it.size }
            var doneBefore = 0L
            for (f in task.files) {
                val dest = File(dir, f.name)
                Downloader.download(f.url, dest, f.size, settings.authToken) { done, fileTotal, speed ->
                    val all = maxOf(total, doneBefore + fileTotal)
                    queue.update(pkg) {
                        it.copy(
                            status = TaskStatus.DOWNLOADING,
                            bytesDone = doneBefore + done,
                            bytesTotal = all,
                            progress = if (all > 0) (doneBefore + done).toFloat() / all else 0f,
                            speedBps = speed,
                            error = null,
                        )
                    }
                }
                doneBefore += dest.length()

                // 2. Проверка SHA-256
                val expected = f.sha256
                if (expected != null) {
                    set(TaskStatus.VERIFYING)
                    val actual = Downloader.sha256(dest) { p ->
                        queue.update(pkg) { it.copy(progress = p) }
                    }
                    if (!actual.equals(expected, ignoreCase = true)) {
                        dest.delete()
                        throw IOException("Контрольная сумма ${f.name} не совпадает — файл удалён, повторите загрузку")
                    }
                }
            }

            // 3. Распаковка архивов (ZIP / XAPK / APKS)
            val stage = File(dir, "extracted")
            val archives = task.files.filter { it.type == FileType.ARCHIVE }
            if (archives.isNotEmpty()) {
                stage.deleteRecursively()
                archives.forEachIndexed { i, a ->
                    set(TaskStatus.EXTRACTING)
                    Extractor.unzip(File(dir, a.name), stage) { p ->
                        queue.update(pkg) { it.copy(progress = (i + p) / archives.size) }
                    }
                }
            }

            // 4. Собираем APK и OBB
            val staged = if (stage.exists()) stage.walkTopDown().filter { it.isFile }.toList() else emptyList()
            val apks = task.files.filter { it.type == FileType.APK }.map { File(dir, it.name) } +
                staged.filter { it.extension.equals("apk", true) }
            val obbs = task.files.filter { it.type == FileType.OBB }.map { File(dir, it.name) } +
                staged.filter { it.extension.equals("obb", true) }

            if (apks.isEmpty() && obbs.isEmpty()) throw IOException("В загруженных файлах нет APK или OBB")

            // 5. Установка APK
            if (apks.isNotEmpty()) {
                set(TaskStatus.INSTALLING)
                ApkInstaller.install(context, apks, pkg) { set(TaskStatus.WAITING_USER) }
            }

            // 6. Копирование OBB
            if (obbs.isNotEmpty()) {
                set(TaskStatus.COPYING_OBB)
                ObbInstaller.copy(pkg, obbs) { p -> queue.update(pkg) { it.copy(progress = p) } }
            }

            queue.update(pkg) { it.copy(status = TaskStatus.COMPLETED, progress = 1f, speedBps = 0, error = null) }
            installed.refresh()
            if (settings.deleteAfterInstall) deleteFiles(pkg)
        } catch (e: CancellationException) {
            queue.update(pkg) { it.copy(status = TaskStatus.CANCELLED, speedBps = 0) }
            throw e
        } catch (e: Exception) {
            queue.update(pkg) {
                it.copy(status = TaskStatus.ERROR, speedBps = 0, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun checkFreeSpace(dir: File, task: DownloadTask) {
        val download = task.files.sumOf { it.size }
        if (download <= 0) return
        val alreadyHave = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val archives = task.files.filter { it.type == FileType.ARCHIVE }.sumOf { it.size }
        // загрузка + распаковка архивов + запас на установку
        val needed = (download - alreadyHave).coerceAtLeast(0) + archives * 2 + download / 2
        val free = StatFs(dir.path).availableBytes
        if (free < needed) {
            throw IOException(
                "Недостаточно места: нужно ~${needed / 1_048_576} МБ, свободно ${free / 1_048_576} МБ"
            )
        }
    }
}
