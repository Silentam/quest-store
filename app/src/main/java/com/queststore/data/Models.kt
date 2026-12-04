package com.queststore.data

/** Тип файла в каталоге. */
enum class FileType {
    /** Обычный APK (или split-APK — все APK приложения ставятся одной сессией). */
    APK,

    /** OBB-файл, копируется в /sdcard/Android/obb/<packageName>/. */
    OBB,

    /** ZIP / XAPK / APKS: внутри ищутся *.apk и *.obb. */
    ARCHIVE;

    companion object {
        fun parse(raw: String?, url: String): FileType = when (raw?.lowercase()) {
            "apk" -> APK
            "obb" -> OBB
            "zip", "xapk", "apks", "archive" -> ARCHIVE
            else -> {
                val path = url.substringBefore('?').lowercase()
                when {
                    path.endsWith(".apk") -> APK
                    path.endsWith(".obb") -> OBB
                    else -> ARCHIVE
                }
            }
        }
    }
}

data class AppFile(
    val type: FileType,
    /** Абсолютный URL (относительные ссылки из каталога уже разрешены). */
    val url: String,
    /** Безопасное имя файла на диске. */
    val name: String,
    /** Размер в байтах (0 — неизвестен). */
    val size: Long,
    /** SHA-256 в hex (необязательно). */
    val sha256: String?,
)

data class CatalogApp(
    val packageName: String,
    val name: String,
    val versionCode: Long,
    val versionName: String,
    val description: String,
    val iconUrl: String?,
    val screenshots: List<String>,
    val category: String?,
    val updated: String?,
    val files: List<AppFile>,
) {
    val totalSize: Long get() = files.sumOf { it.size }
}

data class Catalog(
    val title: String,
    val apps: List<CatalogApp>,
    val fetchedAt: Long,
)

enum class TaskStatus(val label: String, val active: Boolean) {
    QUEUED("В очереди", true),
    DOWNLOADING("Загрузка", true),
    VERIFYING("Проверка файлов", true),
    EXTRACTING("Распаковка", true),
    INSTALLING("Установка", true),
    WAITING_USER("Подтвердите установку", true),
    COPYING_OBB("Копирование OBB", true),
    COMPLETED("Установлено", false),
    ERROR("Ошибка", false),
    CANCELLED("Отменено", false),
}

data class DownloadTask(
    val packageName: String,
    val name: String,
    val versionCode: Long,
    val versionName: String,
    val iconUrl: String?,
    val files: List<AppFile>,
    val status: TaskStatus = TaskStatus.QUEUED,
    /** 0f..1f — прогресс текущего этапа. */
    val progress: Float = 0f,
    val bytesDone: Long = 0,
    val bytesTotal: Long = 0,
    val speedBps: Long = 0,
    val error: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        fun from(app: CatalogApp) = DownloadTask(
            packageName = app.packageName,
            name = app.name,
            versionCode = app.versionCode,
            versionName = app.versionName,
            iconUrl = app.iconUrl,
            files = app.files,
            bytesTotal = app.totalSize,
        )
    }
}
