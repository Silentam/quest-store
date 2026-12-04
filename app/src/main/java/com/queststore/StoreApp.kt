package com.queststore

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.queststore.data.CatalogRepository
import com.queststore.data.SettingsStore
import com.queststore.device.InstalledAppsRepository
import com.queststore.download.DownloadQueue
import com.queststore.install.InstallPipeline
import okhttp3.OkHttpClient

class StoreApp : Application(), ImageLoaderFactory {

    lateinit var settings: SettingsStore
        private set
    lateinit var catalog: CatalogRepository
        private set
    lateinit var installed: InstalledAppsRepository
        private set
    lateinit var queue: DownloadQueue
        private set
    lateinit var pipeline: InstallPipeline
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        catalog = CatalogRepository(this, settings)
        installed = InstalledAppsRepository(this)
        queue = DownloadQueue(this)
        pipeline = InstallPipeline(this, queue, settings, installed)
    }

    /** Coil: добавляем токен авторизации к запросам картинок (иконки, скриншоты). */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient {
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val token = settings.authToken
                        val request = if (token.isBlank()) chain.request()
                        else chain.request().newBuilder()
                            .header("Authorization", "Bearer $token")
                            .build()
                        chain.proceed(request)
                    }
                    .build()
            }
            .crossfade(true)
            .build()
}
