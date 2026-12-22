package com.fadiga.cinetv.data

enum class Kind(val prefix: String) { MOVIE("movie"), SERIES("series") }

data class Category(val id: String, val name: String, val adult: Boolean = false)

/** Título mostrado na grade: só o necessário para desenhar a capa. */
data class Card(val kind: Kind, val sid: Int, val gkey: String, val name: String, val year: Int?, val icon: String?) {
    val key: String get() = "${kind.prefix}:$gkey"
}

/** Uma versão do título (qualidade, áudio, arquivo). */
data class Variant(val sid: Int, val ext: String?, val quality: String?, val audio: String?, val label: String)

data class Info(val plot: String?, val genre: String?, val minutes: Int?, val year: String?, val cover: String?)

data class LiveVariant(val streamId: Int, val quality: String?, val label: String)

data class Channel(
    val key: String,
    val name: String,
    val icon: String?,
    val catIds: Set<String>,
    val variants: List<LiveVariant>,
    val adult: Boolean,
    val region: String?,
    val num: Int,
    /** rede aberta (Globo, SBT...) ou null */
    val net: String?,
    /** posição entre os canais pagos mais assistidos, ou -1 */
    val premium: Int,
    val intl: Boolean,
    val h24: Boolean,
)

data class Episode(
    val id: String, val season: Int, val num: Int, val title: String,
    val ext: String?, val plot: String?, val durationSecs: Int?,
)

data class EpgEntry(val title: String, val start: Long, val end: Long, val desc: String? = null)

object Quality {
    /** Ordem de preferência: a escolhida em Ajustes, depois as mais leves; 4K só por último em TV HD. */
    fun rank(q: String?, preferred: String): Int {
        if (q == preferred) return 0
        return if (preferred == "4K") when (q) { "FHD" -> 1; "HD" -> 2; null -> 3; "SD" -> 4; else -> 5 }
        else if (preferred == "FHD") when (q) { "HD" -> 1; null -> 2; "SD" -> 3; "4K" -> 4; else -> 5 }
        else when (q) { null -> 1; "FHD" -> 2; "SD" -> 3; "4K" -> 4; else -> 5 }
    }
}
