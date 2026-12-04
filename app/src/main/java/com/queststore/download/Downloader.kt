package com.queststore.download

import com.queststore.data.Http
import com.queststore.data.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * HTTP-загрузчик с докачкой (Range) и повторами.
 * Заменяет rclone из ApprenticeVR.
 */
object Downloader {

    private const val MAX_ATTEMPTS = 5

    suspend fun download(
        url: String,
        dest: File,
        expectedSize: Long,
        token: String?,
        onProgress: (done: Long, total: Long, speedBps: Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (dest.exists() && (expectedSize <= 0 || dest.length() == expectedSize)) {
            onProgress(dest.length(), dest.length(), 0)
            return@withContext
        }
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")

        var attempt = 0
        while (true) {
            try {
                downloadOnce(url, part, expectedSize, token, onProgress)
                break
            } catch (e: HttpException) {
                if (e.code in 400..499 && e.code != 408 && e.code != 429) throw e
                if (++attempt >= MAX_ATTEMPTS) throw e
            } catch (e: IOException) {
                if (++attempt >= MAX_ATTEMPTS) throw e
            }
            delay(2000L * attempt)
        }
        dest.delete()
        if (!part.renameTo(dest)) throw IOException("Не удалось сохранить ${dest.name}")
    }

    private suspend fun downloadOnce(
        url: String,
        part: File,
        expected: Long,
        token: String?,
        onProgress: (Long, Long, Long) -> Unit,
    ) {
        var existing = if (part.exists()) part.length() else 0L
        if (expected > 0 && existing == expected) return
        if (expected > 0 && existing > expected) {
            part.delete(); existing = 0
        }

        val conn = Http.open(url, token)
        if (existing > 0) conn.setRequestProperty("Range", "bytes=$existing-")
        try {
            val code = conn.responseCode
            if (code == 416) {
                // Сервер не принял диапазон — начнём заново при следующей попытке.
                part.delete()
                throw IOException("HTTP 416, перезапуск загрузки")
            }
            if (code >= 400) throw HttpException(code, "HTTP $code при загрузке ${part.name.removeSuffix(".part")}")

            val append = code == 206
            val start = if (append) existing else 0L
            val len = conn.contentLengthLong
            val total = if (len >= 0) start + len else expected

            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(256 * 1024)
                    var done = start
                    var lastT = System.nanoTime()
                    var lastBytes = done
                    var speed = 0L
                    onProgress(done, total, 0)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.nanoTime()
                        if (now - lastT >= 1_000_000_000L) {
                            speed = (done - lastBytes) * 1_000_000_000L / (now - lastT)
                            lastT = now
                            lastBytes = done
                            onProgress(done, total, speed)
                        }
                    }
                    onProgress(done, total, speed)
                }
            }
            if (expected > 0 && part.length() != expected) {
                throw IOException("Размер ${part.length()} не совпадает с ожидаемым $expected")
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun sha256(file: File, onProgress: (Float) -> Unit = {}): String =
        withContext(Dispatchers.IO) {
            val md = MessageDigest.getInstance("SHA-256")
            val total = file.length().coerceAtLeast(1)
            var done = 0L
            file.inputStream().use { input ->
                val buf = ByteArray(1024 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                    done += n
                    onProgress(done.toFloat() / total)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
}
