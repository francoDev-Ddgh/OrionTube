package com.oriontube.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.oriontube.app.data.settings.AppPreferences
import com.oriontube.app.data.stream.NewPipeSource

/** Configuración global de Coil y de las cookies del extractor. */
class OrionTubeApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        NewPipeSource.updateCookies(AppPreferences(this).cookies)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .crossfade(true)
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizePercent(0.03)
                .build()
        }
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .build()
}
