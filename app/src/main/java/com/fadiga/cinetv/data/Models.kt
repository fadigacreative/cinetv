package com.fadiga.cinetv.data

import kotlinx.serialization.Serializable
import kotlin.math.log10

@Serializable
data class Category(val id: String, val name: String)

@Serializable
data class VodRaw(
    val id: Int,
    val name: String,
    val icon: String? = null,
    val catId: String? = null,
    val ext: String? = null,
    val added: Long = 0,
    val tmdbId: Int? = null,
    val rating: Double? = null,
)

@Serializable
data class SeriesRaw(
    val id: Int,
    val name: String,
    val cover: String? = null,
    val catId: String? = null,
    val added: Long = 0,
    val tmdbId: Int? = null,
    val rating: Double? = null,
    val plot: String? = null,
    val genre: String? = null,
    val year: Int? = null,
)

@Serializable
data class LiveRaw(
    val id: Int,
    val name: String,
    val icon: String? = null,
    val catId: String? = null,
    val epgId: String? = null,
    val num: Int = 0,
)

@Serializable
data class CatalogCache(
    val fetchedAt: Long,
    val vodCats: List<Category> = emptyList(),
    val seriesCats: List<Category> = emptyList(),
    val liveCats: List<Category> = emptyList(),
    val vod: List<VodRaw> = emptyList(),
    val series: List<SeriesRaw> = emptyList(),
    val live: List<LiveRaw> = emptyList(),
)

/** Dados do TMDB. id == 0 significa "procurado e não encontrado". */
@Serializable
data class TmdbInfo(
    val id: Int,
    val type: String = "movie",
    val title: String = "",
    val originalTitle: String = "",
    val overview: String = "",
    val poster: String? = null,
    val backdrop: String? = null,
    val year: Int? = null,
    val vote: Double = 0.0,
    val votes: Int = 0,
    val popularity: Double = 0.0,
    val genreIds: List<Int> = emptyList(),
    val keywords: List<String> = emptyList(),
    val runtime: Int? = null,
    val lang: String? = null,
    val countries: List<String> = emptyList(),
    val collection: String? = null,
    val cast: List<String> = emptyList(),
    val director: String? = null,
    val imdbId: String? = null,
    val fetchedAt: Long = 0,
)

/** Notas do OMDb (IMDb, Rotten Tomatoes, Metacritic). */
@Serializable
data class OmdbInfo(
    val imdb: Double? = null,
    val imdbVotes: Int = 0,
    val rotten: Int? = null,
    val metacritic: Int? = null,
    val awards: String? = null,
    val rated: String? = null,
    val fetchedAt: Long = 0,
)

enum class Kind { MOVIE, SERIES }

data class Variant(
    val streamId: Int,
    val ext: String?,
    val quality: String?,
    val audio: String?,
    val label: String,
    val catId: String?,
)

data class Title(
    val key: String,
    val kind: Kind,
    val name: String,
    val year: Int?,
    val info: TmdbInfo?,
    val variants: List<Variant>,
    val catIds: Set<String>,
    val added: Long,
    val adult: Boolean,
    val fallbackPoster: String?,
    val providerRating: Double?,
    val plot: String?,
    val genres: Set<String>,
    val themes: Set<String>,
    val omdb: OmdbInfo? = null,
) {
    val displayName: String get() = info?.title?.takeIf { it.isNotBlank() } ?: name
    val poster: String?
        get() = info?.poster?.let { "https://image.tmdb.org/t/p/w342$it" } ?: fallbackPoster
    val backdrop: String?
        get() = info?.backdrop?.let { "https://image.tmdb.org/t/p/w1280$it" }
    val displayYear: Int? get() = info?.year ?: year
    val overview: String get() = info?.overview?.takeIf { it.isNotBlank() } ?: plot.orEmpty()
    val votes: Int get() = info?.votes ?: 0
    val popularity: Double get() = info?.popularity ?: 0.0

    /** nota exibida (TMDB ou do provedor) */
    val rating: Double?
        get() = omdb?.imdb ?: info?.takeIf { it.votes > 0 }?.vote ?: providerRating?.takeIf { it > 0 }

    /** nota "justa": puxa para a média quando há poucos votos */
    val score: Double = run {
        val i = info
        val o = omdb
        when {
            o?.imdb != null && o.imdbVotes > 0 && i != null && i.votes > 0 ->
                (bayes(o.imdb, o.imdbVotes / 10) * 2 + bayes(i.vote, i.votes)) / 3
            o?.imdb != null && o.imdbVotes > 0 -> bayes(o.imdb, o.imdbVotes / 10)
            i != null && i.votes > 0 -> bayes(i.vote, i.votes)
            providerRating != null && providerRating > 0 -> bayes(providerRating, 15)
            else -> 5.0
        }
    }

    val relevance: Double = run {
        val y = displayYear ?: 0
        val recent = if (y >= CURRENT_YEAR - 1) 0.6 else if (y >= CURRENT_YEAR - 4) 0.2 else 0.0
        score + log10(1 + popularity) * 0.9 + recent
    }

    val bestQuality: String?
        get() = variants.mapNotNull { it.quality }.minByOrNull { qualityRank(it) }

    val hasDub: Boolean get() = variants.any { it.audio == "DUB" }
    val hasLeg: Boolean get() = variants.any { it.audio == "LEG" }

    fun passesMinRating(min: Double): Boolean {
        if (min <= 0) return true
        val o = omdb
        if (o?.imdb != null && o.imdbVotes >= 250) return o.imdb >= min
        val i = info
        return if (i != null && i.id > 0) i.votes >= 25 && i.vote >= min
        else (providerRating ?: 0.0) >= min
    }

    companion object {
        val CURRENT_YEAR = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        fun bayes(r: Double, v: Int, m: Int = 150, c: Double = 6.3): Double =
            (v.toDouble() / (v + m)) * r + (m.toDouble() / (v + m)) * c

        fun qualityRank(q: String?): Int = when (q) {
            "FHD" -> 0; "4K" -> 1; "HD" -> 2; "SD" -> 3; else -> 4
        }
    }
}

data class LiveVariant(val streamId: Int, val quality: String?, val label: String, val epgId: String?)

data class Channel(
    val key: String,
    val name: String,
    val icon: String?,
    val catIds: Set<String>,
    val variants: List<LiveVariant>,
    val adult: Boolean,
    val region: String?,
    val num: Int,
)

data class Episode(
    val id: String,
    val season: Int,
    val num: Int,
    val title: String,
    val ext: String?,
    val plot: String?,
    val image: String?,
    val durationSecs: Int?,
)

data class EpgEntry(val title: String, val start: Long, val end: Long, val desc: String? = null)
