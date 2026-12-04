# Quest Store (клиент-установщик для Meta Quest 3S)

Нативное 2D-приложение на **Kotlin + Jetpack Compose** для автономных шлемов Meta Quest (Horizon OS / Android ARM64), повторяющее архитектуру **ApprenticeVR**, но работающее прямо внутри очков со своим сервером каталога.

---

## Соответствие модулей с ApprenticeVR

| ApprenticeVR (Electron / ПК) | Quest Store (Android / Quest 3S) |
|---|---|
| `src/main/services/gameService.ts` + `mirrorService.ts` | `data/CatalogRepository.kt`, `data/CatalogParser` (`Json.kt`), `data/SettingsStore.kt` |
| `src/main/services/adbService.ts` | `device/InstalledAppsRepository.kt` (`PackageManager`), `device/DeviceActions.kt` (`BatteryManager`, `StatFs`) |
| `src/main/services/download/queueManager.ts` | `download/DownloadQueue.kt` (JSON-очередь в `filesDir`) |
| `src/main/services/download/downloadProcessor.ts` | `download/Downloader.kt` (HTTP/HTTPS + докачка `Range` + SHA-256) + `download/DownloadService.kt` (`ForegroundService` с `WakeLock` и `WifiLock`) |
| `src/main/services/download/extractionProcessor.ts` | `install/Extractor.kt` (распаковка `ZIP` / `XAPK` / `APKS` с защитой от zip-slip) |
| `src/main/services/download/installationProcessor.ts` | `install/InstallPipeline.kt`, `install/ApkInstaller.kt` (мульти-APK сессии `PackageInstaller`), `install/ObbInstaller.kt` (`/sdcard/Android/obb/<pkg>`) |
| `src/renderer/src/components/*` | `ui/screens/*` (`MainScreen`, `LibraryScreen`, `AppDetailsDialog`, `DownloadsScreen`, `SettingsScreen`) с поддержкой hover от луча VR-контроллера |

---

## Формат `catalog.json`

Клиент ожидает по адресу из настроек JSON следующего вида (все относительные пути автоматически разрешаются относительно URL самого `catalog.json`):

```json
{
  "title": "My VR Lab Store",
  "apps": [
    {
      "packageName": "com.example.vrgame",
      "name": "VR Lab Demo",
      "versionCode": 12,
      "versionName": "1.2.0",
      "category": "Action",
      "updated": "2026-12-04",
      "description": "Описание проекта, управление и список изменений.",
      "icon": "apps/com.example.vrgame/cover.jpg",
      "screenshots": [
        "apps/com.example.vrgame/shot1.jpg",
        "apps/com.example.vrgame/shot2.jpg"
      ],
      "files": [
        {
          "type": "apk",
          "url": "apps/com.example.vrgame/base.apk",
          "name": "base.apk",
          "size": 85400120,
          "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        },
        {
          "type": "obb",
          "url": "apps/com.example.vrgame/main.12.com.example.vrgame.obb",
          "name": "main.12.com.example.vrgame.obb",
          "size": 1048576000
        }
      ]
    },
    {
      "packageName": "com.example.bundled",
      "name": "Bundled XAPK Sample",
      "versionCode": 3,
      "versionName": "0.3.0",
      "description": "Пример раздачи единым архивом .xapk или .zip (внутри *.apk и *.obb).",
      "icon": "apps/com.example.bundled/cover.png",
      "files": [
        {
          "type": "xapk",
          "url": "apps/com.example.bundled/release-0.3.0.xapk",
          "size": 524288000
        }
      ]
    }
  ]
}
```

Поддерживаемые значения `files[].type`:
- `"apk"` — одиночный APK или несколько split-APK (все APK одного релиза устанавливаются в одной транзакции `PackageInstaller.Session`).
- `"obb"` — файл кэша, автоматически копируется в `/sdcard/Android/obb/<packageName>/`.
- `"zip"` / `"xapk"` / `"apks"` / `"archive"` — архив без пароля, из которого рекурсивно извлекаются все `*.apk` и `*.obb` с последующей установкой.

Поле `sha256` необязательно: если указано, перед установкой проверяется контрольная сумма скачанного файла.
Если сервер закрыт авторизацией, в настройках приложения можно указать `Bearer`-токен — он передаётся в заголовке `Authorization: Bearer <token>` для JSON, иконок и файлов.

---

## Сборка через WSL (Ubuntu) без Android Studio

1. Откройте терминал WSL и перейдите в папку проекта:
   ```bash
   cd /mnt/c/Users/Qewa/Documents/apprenticeVr-1.3.4/quest-store
   ```
2. Один раз настройте JDK 17 и консольный Android SDK:
   ```bash
   bash scripts/setup-wsl.sh
   ```
3. Соберите APK:
   ```bash
   bash ./gradlew assembleDebug
   ```
   Готовый файл появится по пути:
   `app/build/outputs/apk/debug/app-debug.apk`

---

## Первая установка на Meta Quest 3S

1. Включите режим разработчика на Quest 3S и подключите шлем по USB.
2. Установите APK магазина один раз с ПК:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. В шлеме откройте **Библиотека → Неизвестные источники (Unknown Sources) → Quest Store**.
4. Перейдите во вкладку **«Настройки»** внутри приложения:
   - Выдайте оба системных разрешения (**Установка неизвестных приложений** и **Доступ ко всем файлам** для OBB).
   - Укажите URL вашего `catalog.json` и нажмите **«Сохранить и синхронизировать»**.
