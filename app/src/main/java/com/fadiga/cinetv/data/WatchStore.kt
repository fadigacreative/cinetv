package com.fadiga.cinetv.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Progresso de reprodução. id: "movie:<streamId>" ou "ep:<episodeId>".
 * titleStream: streamId do filme ou da série (para achar o título no catálogo).
 */
@Serializable
data class Progress(
    val id: String,
    val kind: String,
    val titleStream: Int,
    val streamId: String,
    val ext: String? = null,
    val label: String = "",
    val pos: Long = 0,
    val dur: Long = 0,
    val at: Long = 0,
)

@Serializable
data class WatchData(
    val progress: Map<String, Progress> = emptyMap(),
    val favs: Set<String> = emptySet(),
    /** streamIds de títulos assistidos (mais recente primeiro) */
    val history: List<String> = emptyList(),
)

class WatchStore(ctx: Context) {
    private val file = File(ctx.filesDir, "watch.json")
    private val _data = MutableStateFlow(load())
    val data: StateFlow<WatchData> = _data.asStateFlow()

    private fun load(): WatchData = runCatching {
        AppJson.decodeFromString(WatchData.serializer(), file.readText())
    }.getOrDefault(WatchData())

    @Synchronized
    private fun update(f: (WatchData) -> WatchData) {
        val n = f(_data.value)
        _data.value = n
        runCatching { file.writeText(AppJson.encodeToString(WatchData.serializer(), n)) }
    }

    fun saveProgress(p: Progress) = update { d ->
        val finished = p.dur > 0 && p.pos > p.dur * 0.93
        val prog = if (finished || p.pos < 20_000) d.progress - p.id else d.progress + (p.id to p)
        val hKey = "${p.kind}:${p.titleStream}"
        d.copy(progress = prog, history = (listOf(hKey) + (d.history - hKey)).take(50))
    }

    fun progressOf(id: String): Progress? = _data.value.progress[id]

    fun toggleFav(key: String) = update { d ->
        d.copy(favs = if (key in d.favs) d.favs - key else d.favs + key)
    }

    fun isFav(key: String) = key in _data.value.favs
}
