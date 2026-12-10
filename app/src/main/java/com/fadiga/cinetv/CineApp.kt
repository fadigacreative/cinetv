package com.fadiga.cinetv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.fadiga.cinetv.data.Http
import com.fadiga.cinetv.data.Prefs
import com.fadiga.cinetv.data.Repository
import com.fadiga.cinetv.data.WatchStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class CineApp : Application(), ImageLoaderFactory {
    lateinit var prefs: Prefs
    lateinit var watch: WatchStore
    lateinit var repo: Repository
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        instance = this
        // guarda o último erro fatal para diagnóstico (Ajustes mostra quando existe)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { filesDir.resolve("last_crash.txt").writeText("${java.util.Date()}\n${e.stackTraceToString().take(6000)}") }
            previous?.uncaughtException(t, e)
        }
        prefs = Prefs(this)
        watch = WatchStore(this)
        repo = Repository(this, prefs, watch, scope)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Http.client)
            .crossfade(150)
            .respectCacheHeaders(false)
            // menos memória por imagem: importante em TVs e projetores simples
            .allowRgb565(true)
            .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.2).build() }
            .diskCache {
                coil.disk.DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(250L * 1024 * 1024).build()
            }
            .build()

    companion object {
        lateinit var instance: CineApp
            private set
    }
}
