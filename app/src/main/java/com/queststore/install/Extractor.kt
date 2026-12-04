package com.queststore.install

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** Распаковка ZIP / XAPK / APKS (заменяет 7z из ApprenticeVR). Защита от zip-slip. */
object Extractor {

    suspend fun unzip(zip: File, dest: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        dest.mkdirs()
        val root = dest.canonicalPath + File.separator
        ZipFile(zip).use { zf ->
            val entries = zf.entries().toList()
            val total = entries.sumOf { it.size.coerceAtLeast(0) }.coerceAtLeast(1)
            var done = 0L
            val buf = ByteArray(256 * 1024)
            for (entry in entries) {
                currentCoroutineContext().ensureActive()
                val out = File(dest, entry.name)
                if (!out.canonicalPath.startsWith(root)) {
                    throw IOException("Недопустимый путь в архиве: ${entry.name}")
                }
                if (entry.isDirectory) {
                    out.mkdirs(); continue
                }
                out.parentFile?.mkdirs()
                zf.getInputStream(entry).use { input ->
                    out.outputStream().use { o ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
                            done += n
                        }
                    }
                }
                onProgress((done.toFloat() / total).coerceIn(0f, 1f))
            }
        }
    }
}
