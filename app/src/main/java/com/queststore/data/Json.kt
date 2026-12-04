package com.queststore.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.net.URLDecoder

/**
 * Разбор catalog.json. Формат описан в README.md.
 * Относительные ссылки (icon, screenshots, files[].url) разрешаются относительно адреса каталога.
 */
object CatalogParser {

    fun parse(text: String, catalogUrl: String, fetchedAt: Long = System.currentTimeMillis()): Catalog {
        val root = JSONObject(text)
        val base = URL(catalogUrl)
        val resolve: (String?) -> String? = { raw ->
            raw?.takeIf { it.isNotBlank() }?.let { URL(base, it).toString() }
        }
        val arr = root.optJSONArray("apps") ?: JSONArray()
        val apps = (0 until arr.length()).mapNotNull { i ->
            runCatching { parseApp(arr.getJSONObject(i), resolve) }.getOrNull()
        }
        return Catalog(
            title = root.str("title") ?: "Каталог",
            apps = apps.distinctBy { it.packageName },
            fetchedAt = fetchedAt,
        )
    }

    private fun parseApp(o: JSONObject, resolve: (String?) -> String?): CatalogApp? {
        val pkg = o.str("packageName") ?: return null
        val filesArr = o.optJSONArray("files") ?: JSONArray()
        val files = (0 until filesArr.length()).mapNotNull { i ->
            val f = filesArr.getJSONObject(i)
            val url = resolve(f.str("url")) ?: return@mapNotNull null
            AppFile(
                type = FileType.parse(f.str("type"), url),
                url = url,
                name = safeFileName(f.str("name") ?: url.substringBefore('?').substringAfterLast('/')),
                size = f.optLong("size", 0L),
                sha256 = f.str("sha256")?.lowercase(),
            )
        }
        if (files.isEmpty()) return null
        val shots = o.optJSONArray("screenshots") ?: JSONArray()
        return CatalogApp(
            packageName = pkg,
            name = o.str("name") ?: pkg,
            versionCode = o.optLong("versionCode", 0L),
            versionName = o.str("versionName") ?: o.optLong("versionCode", 0L).toString(),
            description = o.str("description") ?: "",
            iconUrl = resolve(o.str("icon")),
            screenshots = (0 until shots.length()).mapNotNull { resolve(shots.optString(it)) },
            category = o.str("category"),
            updated = o.str("updated"),
            files = files,
        )
    }

    private fun safeFileName(raw: String): String {
        val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val name = File(decoded).name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return name.ifBlank { "file.bin" }
    }
}

internal fun JSONObject.str(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

// ---------- сериализация очереди ----------

internal fun AppFile.toJson(): JSONObject = JSONObject()
    .put("type", type.name)
    .put("url", url)
    .put("name", name)
    .put("size", size)
    .put("sha256", sha256 ?: JSONObject.NULL)

internal fun appFileFromJson(o: JSONObject) = AppFile(
    type = runCatching { FileType.valueOf(o.getString("type")) }.getOrDefault(FileType.ARCHIVE),
    url = o.getString("url"),
    name = o.getString("name"),
    size = o.optLong("size", 0L),
    sha256 = o.str("sha256"),
)

internal fun DownloadTask.toJson(): JSONObject = JSONObject()
    .put("packageName", packageName)
    .put("name", name)
    .put("versionCode", versionCode)
    .put("versionName", versionName)
    .put("iconUrl", iconUrl ?: JSONObject.NULL)
    .put("files", JSONArray().apply { files.forEach { put(it.toJson()) } })
    .put("status", status.name)
    .put("progress", progress.toDouble())
    .put("bytesDone", bytesDone)
    .put("bytesTotal", bytesTotal)
    .put("error", error ?: JSONObject.NULL)
    .put("addedAt", addedAt)

internal fun downloadTaskFromJson(o: JSONObject): DownloadTask {
    val files = o.optJSONArray("files") ?: JSONArray()
    return DownloadTask(
        packageName = o.getString("packageName"),
        name = o.optString("name"),
        versionCode = o.optLong("versionCode"),
        versionName = o.optString("versionName"),
        iconUrl = o.str("iconUrl"),
        files = (0 until files.length()).map { appFileFromJson(files.getJSONObject(it)) },
        status = runCatching { TaskStatus.valueOf(o.getString("status")) }.getOrDefault(TaskStatus.ERROR),
        progress = o.optDouble("progress", 0.0).toFloat(),
        bytesDone = o.optLong("bytesDone"),
        bytesTotal = o.optLong("bytesTotal"),
        error = o.str("error"),
        addedAt = o.optLong("addedAt", System.currentTimeMillis()),
    )
}
