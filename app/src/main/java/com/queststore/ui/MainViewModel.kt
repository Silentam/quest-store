package com.queststore.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.queststore.StoreApp
import com.queststore.data.Catalog
import com.queststore.data.CatalogApp
import com.queststore.data.DownloadTask
import com.queststore.device.InstalledApp
import com.queststore.download.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryFilter(val label: String) {
    ALL("Все"),
    INSTALLED("Установленные"),
    UPDATES("Обновления"),
    NOT_INSTALLED("Не установленные"),
}

enum class LibrarySort(val label: String) {
    NAME("По названию"),
    UPDATED("По дате обновления"),
    SIZE("По размеру"),
}

enum class AppState { NOT_INSTALLED, INSTALLED, UPDATE, IN_QUEUE }

data class LibraryItem(
    val app: CatalogApp,
    val installed: InstalledApp?,
    val task: DownloadTask?,
) {
    val state: AppState
        get() = when {
            task != null && task.status.active -> AppState.IN_QUEUE
            installed == null -> AppState.NOT_INSTALLED
            installed.versionCode < app.versionCode -> AppState.UPDATE
            else -> AppState.INSTALLED
        }
}

data class LibraryState(
    val items: List<LibraryItem> = emptyList(),
    val counts: Map<LibraryFilter, Int> = emptyMap(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StoreApp
    val settings get() = app.settings

    val tasks: StateFlow<List<DownloadTask>> = app.queue.tasks
    val catalog: StateFlow<Catalog?> = app.catalog.catalog

    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _filter = MutableStateFlow(LibraryFilter.ALL)
    val filter = _filter.asStateFlow()
    private val _sort = MutableStateFlow(LibrarySort.NAME)
    val sort = _sort.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing = _syncing.asStateFlow()
    private val _syncError = MutableStateFlow<String?>(null)
    val syncError = _syncError.asStateFlow()

    val library: StateFlow<LibraryState> = combine(
        catalog, app.installed.apps, tasks, _query, combine(_filter, _sort) { f, s -> f to s },
    ) { cat, inst, taskList, q, fs ->
        buildLibrary(cat, inst, taskList, q, fs.first, fs.second)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, LibraryState())

    init {
        viewModelScope.launch {
            app.catalog.loadCached()
            app.installed.refresh()
            val c = catalog.value
            if (c == null || System.currentTimeMillis() - c.fetchedAt > 30 * 60 * 1000L) refreshCatalog()
        }
        if (app.queue.hasQueued()) DownloadService.start(app)
    }

    private fun buildLibrary(
        cat: Catalog?,
        inst: Map<String, InstalledApp>,
        taskList: List<DownloadTask>,
        q: String,
        filter: LibraryFilter,
        sort: LibrarySort,
    ): LibraryState {
        val byPkg = taskList.associateBy { it.packageName }
        val all = cat?.apps.orEmpty().map { LibraryItem(it, inst[it.packageName], byPkg[it.packageName]) }
        val searched = if (q.isBlank()) all else all.filter {
            it.app.name.contains(q, true) || it.app.packageName.contains(q, true)
        }
        val counts = LibraryFilter.entries.associateWith { f -> searched.count { matches(it, f) } }
        val filtered = searched.filter { matches(it, filter) }
        val sorted = when (sort) {
            LibrarySort.NAME -> filtered.sortedBy { it.app.name.lowercase() }
            LibrarySort.UPDATED -> filtered.sortedByDescending { it.app.updated ?: "" }
            LibrarySort.SIZE -> filtered.sortedByDescending { it.app.totalSize }
        }
        return LibraryState(sorted, counts)
    }

    private fun matches(item: LibraryItem, f: LibraryFilter) = when (f) {
        LibraryFilter.ALL -> true
        LibraryFilter.INSTALLED -> item.installed != null
        LibraryFilter.UPDATES -> item.installed != null && item.installed.versionCode < item.app.versionCode
        LibraryFilter.NOT_INSTALLED -> item.installed == null
    }

    fun setQuery(q: String) { _query.value = q }
    fun setFilter(f: LibraryFilter) { _filter.value = f }
    fun setSort(s: LibrarySort) { _sort.value = s }

    fun refreshCatalog() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            _syncError.value = null
            app.catalog.refresh().onFailure { _syncError.value = it.message ?: it.javaClass.simpleName }
            _syncing.value = false
        }
    }

    fun onResume() {
        viewModelScope.launch { app.installed.refresh() }
    }

    fun install(catalogApp: CatalogApp) {
        app.queue.enqueue(catalogApp)
        DownloadService.start(app)
    }

    fun cancel(pkg: String) = DownloadService.cancel(app, pkg)

    fun retry(pkg: String) {
        app.queue.retry(pkg)
        DownloadService.start(app)
    }

    fun remove(pkg: String) {
        app.queue.remove(pkg)
        viewModelScope.launch(Dispatchers.IO) { app.pipeline.deleteFiles(pkg) }
    }

    fun clearFinished() = app.queue.clearFinished()

    fun saveServer(url: String, token: String) {
        settings.catalogUrl = url.trim()
        settings.authToken = token.trim()
        refreshCatalog()
    }

    suspend fun cacheSize(): Long = withContext(Dispatchers.IO) { app.pipeline.cacheSize() }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        val active = tasks.value.filter { it.status.active }.map { it.packageName }.toSet()
        app.pipeline.clearCache(active)
    }
}
