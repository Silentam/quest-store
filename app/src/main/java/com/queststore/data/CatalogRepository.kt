package com.queststore.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Загрузка каталога с сервера + кэш на диске (работает офлайн с последней копией). */
class CatalogRepository(context: Context, private val settings: SettingsStore) {

    private val cacheFile = File(context.filesDir, "catalog-cache.json")
    private val _catalog = MutableStateFlow<Catalog?>(null)
    val catalog: StateFlow<Catalog?> = _catalog.asStateFlow()

    suspend fun loadCached() = withContext(Dispatchers.IO) {
        if (_catalog.value != null || !cacheFile.exists()) return@withContext
        runCatching {
            val o = JSONObject(cacheFile.readText())
            _catalog.value = CatalogParser.parse(
                o.getString("body"), o.getString("url"), o.optLong("fetchedAt")
            )
        }
    }

    suspend fun refresh(): Result<Catalog> = withContext(Dispatchers.IO) {
        runCatching {
            val url = settings.catalogUrl
            val conn = Http.open(url, settings.authToken)
            conn.setRequestProperty("Accept", "application/json")
            val body = try {
                val code = conn.responseCode
                if (code !in 200..299) throw HttpException(code, "Сервер ответил HTTP $code")
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val now = System.currentTimeMillis()
            val parsed = CatalogParser.parse(body, url, now)
            cacheFile.writeText(
                JSONObject().put("url", url).put("fetchedAt", now).put("body", body).toString()
            )
            _catalog.value = parsed
            parsed
        }
    }
}
