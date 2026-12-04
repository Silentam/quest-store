package com.queststore.download

import android.content.Context
import com.queststore.data.CatalogApp
import com.queststore.data.DownloadTask
import com.queststore.data.TaskStatus
import com.queststore.data.downloadTaskFromJson
import com.queststore.data.toJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import java.io.File

/** Очередь загрузок, сохраняется в JSON (аналог queueManager.ts). */
class DownloadQueue(context: Context) {

    private val file = File(context.filesDir, "download-queue.json")
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val saveLock = Any()
    @Volatile private var lastSave = 0L

    init {
        load()
    }

    private fun load() {
        if (!file.exists()) return
        val loaded = runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { downloadTaskFromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        // Процесс был убит посреди работы — помечаем как прерванные (QUEUED оставляем).
        _tasks.value = loaded.map {
            if (it.status.active && it.status != TaskStatus.QUEUED)
                it.copy(status = TaskStatus.ERROR, error = "Прервано. Нажмите «Повторить».", speedBps = 0)
            else it
        }
    }

    private fun save(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSave < 2000) return
        synchronized(saveLock) {
            lastSave = now
            val arr = JSONArray().apply { _tasks.value.forEach { put(it.toJson()) } }
            runCatching {
                val tmp = File(file.path + ".tmp")
                tmp.writeText(arr.toString())
                tmp.renameTo(file)
            }
        }
    }

    fun get(pkg: String): DownloadTask? = _tasks.value.firstOrNull { it.packageName == pkg }

    fun next(): DownloadTask? = _tasks.value.firstOrNull { it.status == TaskStatus.QUEUED }

    fun hasQueued(): Boolean = next() != null

    /** Добавить (или заменить завершённую/ошибочную) задачу. */
    fun enqueue(app: CatalogApp): Boolean {
        var added = false
        _tasks.update { list ->
            val existing = list.firstOrNull { it.packageName == app.packageName }
            if (existing != null && existing.status.active) list
            else {
                added = true
                list.filterNot { it.packageName == app.packageName } + DownloadTask.from(app)
            }
        }
        save(force = true)
        return added
    }

    fun update(pkg: String, transform: (DownloadTask) -> DownloadTask) {
        var statusChanged = false
        _tasks.update { list ->
            list.map {
                if (it.packageName == pkg) {
                    val n = transform(it)
                    if (n.status != it.status) statusChanged = true
                    n
                } else it
            }
        }
        save(force = statusChanged)
    }

    fun retry(pkg: String) = update(pkg) {
        if (it.status.active) it
        else it.copy(status = TaskStatus.QUEUED, error = null, progress = 0f, speedBps = 0)
    }

    fun remove(pkg: String) {
        _tasks.update { list -> list.filterNot { it.packageName == pkg && !it.status.active } }
        save(force = true)
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.status.active } }
        save(force = true)
    }
}
