package com.queststore.install

import android.os.Environment
import com.queststore.device.DeviceActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Копирование OBB в /sdcard/Android/obb/<package>/ (замена `adb push` из ApprenticeVR).
 * Требуется доступ «Ко всем файлам» (MANAGE_EXTERNAL_STORAGE) + REQUEST_INSTALL_PACKAGES —
 * с этой парой Android 11+ разрешает писать в чужие Android/obb.
 */
object ObbInstaller {

    suspend fun copy(packageName: String, files: List<File>, onProgress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            if (!DeviceActions.hasAllFilesAccess()) {
                throw IllegalStateException(
                    "Нет доступа «Ко всем файлам» для копирования OBB. Включите его в Настройках магазина."
                )
            }
            val dir = File(Environment.getExternalStorageDirectory(), "Android/obb/$packageName")
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Не удалось создать папку $dir")

            val total = files.sumOf { it.length() }.coerceAtLeast(1)
            var done = 0L
            val buf = ByteArray(1024 * 1024)
            for (src in files) {
                val target = File(dir, src.name)
                if (target.exists() && target.length() == src.length()) {
                    done += src.length(); onProgress(done.toFloat() / total); continue
                }
                val tmp = File(dir, src.name + ".tmp")
                src.inputStream().use { input ->
                    tmp.outputStream().use { out ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                target.delete()
                if (!tmp.renameTo(target)) throw IOException("Не удалось записать ${target.name}")
            }
        }
}
