package com.fadiga.cinetv.data

enum class Sort(val label: String) {
    RELEVANCE("Relevância"),
    RATING("Melhor nota"),
    POPULAR("Popularidade"),
    NEWEST("Mais novos"),
    ADDED("Adicionados"),
    AZ("A–Z"),
}

data class Filters(
    val sort: Sort = Sort.RELEVANCE,
    val minRating: Double = 0.0,
    val audio: String? = null,
    val quality: String? = null,
    val decade: Int? = null,
)

val MIN_RATINGS = listOf(0.0, 5.0, 6.0, 6.5, 7.0, 7.5, 8.0)
val DECADES = listOf<Int?>(null, 2020, 2010, 2000, 1990, 1980, 1970)

fun decadeLabel(d: Int?) = when (d) {
    null -> "Todas"
    1970 -> "Até 70s"
    else -> "${d}s"
}

fun List<Title>.applyFilters(f: Filters): List<Title> {
    var l = asSequence()
    if (f.minRating > 0) l = l.filter { it.passesMinRating(f.minRating) }
    if (f.audio == "DUB") l = l.filter { it.hasDub || it.variants.all { v -> v.audio == null } }
    if (f.audio == "LEG") l = l.filter { it.hasLeg }
    if (f.quality != null) l = l.filter { t -> t.variants.any { it.quality == f.quality } }
    if (f.decade != null) l = l.filter {
        val y = it.displayYear ?: return@filter false
        if (f.decade == 1970) y < 1980 else y in f.decade until f.decade + 10
    }
    val list = l.toList()
    return when (f.sort) {
        Sort.RELEVANCE -> list.sortedByDescending { it.relevance }
        Sort.RATING -> list.sortedByDescending { it.score }
        Sort.POPULAR -> list.sortedByDescending { it.popularity }
        Sort.NEWEST -> list.sortedWith(compareByDescending<Title> { it.displayYear ?: 0 }.thenByDescending { it.popularity })
        Sort.ADDED -> list.sortedByDescending { it.added }
        Sort.AZ -> list.sortedBy { norm(it.displayName) }
    }
}

sealed class Section(val label: String, val group: String) {
    data object All : Section("Tudo", "")
    data object Launches : Section("Lançamentos", "")
    data object Recent : Section("Adicionados recentemente", "")
    data object Trending : Section("Em alta", "")
    data object TopRated : Section("Mais bem avaliados", "")
    data object FourK : Section("4K", "")
    data object Continue : Section("Continuar assistindo", "")
    data object Favorites : Section("Favoritos", "")
    data class Genre(val name: String) : Section(name, "Gêneros")
    data class Theme(val name: String) : Section(name, "Temas")
    data class Provider(val id: String, val name: String) : Section(name, "Categorias da lista")
    data object AdultSec : Section("Adultos", "Restrito")
}

object CatalogLogic {
    fun sections(titles: List<Title>, providerCats: List<Category>): List<Pair<Section, Int>> {
        val safe = titles.filter { !it.adult }
        val out = mutableListOf<Pair<Section, Int>>()
        out += Section.All to safe.size
        out += Section.Continue to -1
        out += Section.Favorites to -1
        out += Section.Launches to launches(safe).size
        out += Section.Trending to -1
        out += Section.TopRated to -1
        out += Section.Recent to -1
        val fk = safe.count { t -> t.variants.any { it.quality == "4K" } }
        if (fk > 0) out += Section.FourK to fk
        safe.flatMap { it.genres }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .forEach { (g, c) -> if (c >= 3) out += Section.Genre(g) to c }
        safe.flatMap { it.themes }.groupingBy { it }.eachCount()
            .entries.sortedBy { it.key }
            .forEach { (g, c) -> if (c >= 3) out += Section.Theme(g) to c }
        val catCount = safe.flatMap { it.catIds }.groupingBy { it }.eachCount()
        providerCats.forEach { c ->
            val n = catCount[c.id] ?: 0
            if (n > 0) out += Section.Provider(c.id, c.name) to n
        }
        if (titles.any { it.adult }) out += Section.AdultSec to -1
        return out
    }

    /** ids de categorias do provedor que são de lançamentos/cinema */
    var launchCatIds: Set<String> = emptySet()

    fun launches(titles: List<Title>) = titles.filter {
        val y = it.displayYear ?: 0
        y >= Title.CURRENT_YEAR - 1 || it.catIds.any { c -> c in launchCatIds }
    }

    fun isLaunchCategory(name: String): Boolean {
        val n = norm(name)
        return listOf("lancamento", "estreia", "cinema", "novidade").any { n.contains(it) }
    }

    /** filtro + ordenação padrão de cada seção (a ordenação escolhida pelo usuário pode sobrepor) */
    fun items(
        section: Section,
        titles: List<Title>,
        watch: WatchData,
        kind: Kind,
    ): Pair<List<Title>, Sort?> {
        val safe = titles.filter { !it.adult }
        return when (section) {
            Section.All -> safe to null
            Section.Launches -> launches(safe) to Sort.POPULAR
            Section.Recent -> safe to Sort.ADDED
            Section.Trending -> safe.filter { it.popularity > 0 } to Sort.POPULAR
            Section.TopRated -> safe.filter { it.votes >= 300 } to Sort.RATING
            Section.FourK -> safe.filter { t -> t.variants.any { it.quality == "4K" } } to null
            Section.Continue -> {
                val prefix = if (kind == Kind.MOVIE) "movie:" else "series:"
                val ids = watch.history.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix).toIntOrNull() }
                val byStream = HashMap<Int, Title>()
                safe.forEach { t -> t.variants.forEach { byStream[it.streamId] = t } }
                ids.mapNotNull { byStream[it] }.distinct() to null
            }
            Section.Favorites -> {
                val prefix = if (kind == Kind.MOVIE) "movie:" else "series:"
                safe.filter { t -> t.variants.any { "$prefix${it.streamId}" in watch.favs } } to null
            }
            is Section.Genre -> safe.filter { section.name in it.genres } to null
            is Section.Theme -> safe.filter { section.name in it.themes } to null
            is Section.Provider -> safe.filter { section.id in it.catIds } to Sort.ADDED
            Section.AdultSec -> titles.filter { it.adult } to Sort.ADDED
        }
    }

    fun similar(t: Title, all: List<Title>, limit: Int = 30): List<Title> {
        val col = t.info?.collection
        return all.asSequence()
            .filter { it !== t && !it.adult && it.kind == t.kind }
            .map { o ->
                var s = 0.0
                if (col != null && o.info?.collection == col) s += 10
                s += (o.themes intersect t.themes).size * 2.5
                s += (o.genres intersect t.genres).size * 1.0
                o to s
            }
            .filter { it.second >= 2.0 }
            .sortedByDescending { it.second + it.first.score * 0.4 }
            .take(limit).map { it.first }.toList()
    }

    /** Textos normalizados de cada título, montados uma vez por catálogo (busca rápida). */
    class SearchEntry(val t: Title, val name: String, val alt: String, val people: String, val tags: String)

    fun searchIndex(titles: List<Title>): List<SearchEntry> = titles.filter { !it.adult }.map { t ->
        SearchEntry(
            t, norm(t.displayName), norm(t.name) + " " + norm(t.info?.originalTitle ?: ""),
            norm((t.info?.cast ?: emptyList()).joinToString(" ") + " " + (t.info?.director ?: "")),
            norm((t.themes + t.genres).joinToString(" ")),
        )
    }

    fun searchIn(q: String, index: List<SearchEntry>, limit: Int = 120): List<Title> {
        val n = norm(q)
        if (n.length < 2) return emptyList()
        val words = n.split(' ')
        return index.asSequence().mapNotNull { e ->
            val s = when {
                e.name == n -> 100.0
                e.name.startsWith(n) -> 60.0
                words.all { e.name.contains(it) } -> 40.0
                words.all { e.alt.contains(it) } -> 30.0
                words.all { e.people.contains(it) } -> 20.0
                words.all { e.tags.contains(it) } -> 5.0
                else -> return@mapNotNull null
            }
            e.t to s + e.t.relevance
        }.sortedByDescending { it.second }.take(limit).map { it.first }.toList()
    }

    fun search(q: String, titles: List<Title>, limit: Int = 120): List<Title> {
        val n = norm(q)
        if (n.length < 2) return emptyList()
        val words = n.split(' ')
        return titles.asSequence().filter { !it.adult }.mapNotNull { t ->
            val name = norm(t.displayName)
            val alt = norm(t.name) + " " + norm(t.info?.originalTitle ?: "")
            val people = norm((t.info?.cast ?: emptyList()).joinToString(" ") + " " + (t.info?.director ?: ""))
            val tags = norm((t.themes + t.genres).joinToString(" "))
            val s = when {
                name == n -> 100.0
                name.startsWith(n) -> 60.0
                words.all { name.contains(it) } -> 40.0
                words.all { alt.contains(it) } -> 30.0
                words.all { people.contains(it) } -> 20.0
                words.all { tags.contains(it) } -> 5.0
                else -> return@mapNotNull null
            }
            t to s + t.relevance
        }.sortedByDescending { it.second }.take(limit).map { it.first }.toList()
    }

    fun preferredVariant(t: Title, prefs: Prefs): Variant {
        val q = prefs.preferredQuality
        val a = prefs.preferredAudio
        return t.variants.sortedWith(
            compareBy<Variant> { if (it.audio == a) 0 else if (it.audio == null) 1 else 2 }
                .thenBy { if (it.quality == q) 0 else 1 + Title.qualityRank(it.quality) }
        ).first()
    }
}
