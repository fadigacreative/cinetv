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
        prefs = Prefs(this)
        watch = WatchStore(this)
        repo = Repository(this, prefs, watch, scope)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Http.client)
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()

    companion object {
        lateinit var instance: CineApp
            private set
    }
}
