package com.fadiga.cinetv.data

/** Gêneros unificados (filmes e séries) em português. */
object Genres {
    private val movie = mapOf(
        28 to listOf("Ação"), 12 to listOf("Aventura"), 16 to listOf("Animação"), 35 to listOf("Comédia"),
        80 to listOf("Crime"), 99 to listOf("Documentário"), 18 to listOf("Drama"), 10751 to listOf("Família"),
        14 to listOf("Fantasia"), 36 to listOf("História"), 27 to listOf("Terror"), 10402 to listOf("Música"),
        9648 to listOf("Mistério"), 10749 to listOf("Romance"), 878 to listOf("Ficção científica"),
        10770 to listOf("Filme de TV"), 53 to listOf("Suspense"), 10752 to listOf("Guerra"), 37 to listOf("Faroeste"),
    )
    private val tv = mapOf(
        10759 to listOf("Ação", "Aventura"), 16 to listOf("Animação"), 35 to listOf("Comédia"), 80 to listOf("Crime"),
        99 to listOf("Documentário"), 18 to listOf("Drama"), 10751 to listOf("Família"), 10762 to listOf("Infantil"),
        9648 to listOf("Mistério"), 10763 to listOf("Notícias"), 10764 to listOf("Reality"),
        10765 to listOf("Ficção científica", "Fantasia"), 10766 to listOf("Novela"), 10767 to listOf("Talk show"),
        10768 to listOf("Guerra", "Política"), 37 to listOf("Faroeste"),
    )

    /** palavras do nome da categoria do provedor -> gênero */
    private val provider = listOf(
        "acao" to "Ação", "action" to "Ação", "aventura" to "Aventura", "animacao" to "Animação",
        "desenho" to "Animação", "animados" to "Animação", "comedia" to "Comédia", "crime" to "Crime",
        "policia" to "Crime", "policial" to "Crime", "documentario" to "Documentário", "drama" to "Drama",
        "familia" to "Família", "infantil" to "Infantil", "kids" to "Infantil", "crianca" to "Infantil",
        "fantasia" to "Fantasia", "historia" to "História", "historico" to "História", "terror" to "Terror",
        "horror" to "Terror", "musica" to "Música", "musical" to "Música", "show" to "Música",
        "misterio" to "Mistério", "romance" to "Romance", "romantico" to "Romance", "ficcao" to "Ficção científica",
        "sci fi" to "Ficção científica", "suspense" to "Suspense", "thriller" to "Suspense", "guerra" to "Guerra",
        "faroeste" to "Faroeste", "western" to "Faroeste", "novela" to "Novela", "novelas" to "Novela",
        "reality" to "Reality", "religioso" to "Religioso", "gospel" to "Religioso", "biblic" to "Religioso",
        "esporte" to "Esportes", "esportes" to "Esportes",
    )

    fun forTitle(kind: Kind, info: TmdbInfo?, catNames: Collection<String>, extra: String?): Set<String> {
        val out = linkedSetOf<String>()
        if (info != null && info.id > 0 && info.genreIds.isNotEmpty()) {
            val map = if (kind == Kind.MOVIE) movie else tv
            info.genreIds.forEach { id -> map[id]?.let { out.addAll(it) } }
            if (kind == Kind.MOVIE && 10751 in info.genreIds && 16 in info.genreIds) out.add("Infantil")
        }
        val sources = catNames.map { norm(it) } + listOfNotNull(extra?.let { norm(it) })
        for (src in sources) {
            val padded = " $src "
            for ((k, g) in provider) {
                if (padded.contains(" $k") ) {
                    // com TMDB, só aproveita do provedor o que o TMDB não cobre bem
                    if (out.isEmpty() || g == "Novela" || g == "Infantil" || g == "Religioso" || g == "Esportes") out.add(g)
                }
            }
        }
        return out
    }
}

/** Temas / subgêneros (alienígenas, viagem no tempo...) a partir das palavras-chave do TMDB. */
object Themes {
    class Theme(val name: String, val terms: List<String>)

    val all = listOf(
        Theme("Alienígenas", listOf("alien", "aliens", "extraterrestrial", "alien invasion", "ufo", "first contact", "alien life-form")),
        Theme("Viagem no tempo", listOf("time travel", "time loop", "time machine", "time paradox")),
        Theme("Espaço sideral", listOf("outer space", "space travel", "astronaut", "spacecraft", "space station", "space mission", "mars", "space opera")),
        Theme("Robôs e IA", listOf("robot", "artificial intelligence (a.i.)", "artificial intelligence", "android", "cyborg", "humanoid robot")),
        Theme("Distopia e fim do mundo", listOf("dystopia", "post-apocalyptic future", "post-apocalyptic", "apocalypse", "end of the world")),
        Theme("Zumbis", listOf("zombie", "zombies", "zombie apocalypse")),
        Theme("Vampiros e lobisomens", listOf("vampire", "werewolf")),
        Theme("Monstros e criaturas", listOf("monster", "kaiju", "giant monster", "creature", "dinosaur", "shark", "shark attack", "sea monster")),
        Theme("Super-heróis", listOf("superhero", "superhero team", "based on comic", "marvel cinematic universe (mcu)", "dc extended universe (dceu)", "super power")),
        Theme("Baseado em fatos reais", listOf("based on true story", "biography", "based on real events", "true crime")),
        Theme("Assaltos e golpes", listOf("heist", "bank robbery", "robbery", "con artist", "swindle", "con man")),
        Theme("Espionagem", listOf("spy", "espionage", "secret agent", "cia", "mi6", "kgb")),
        Theme("Serial killer", listOf("serial killer", "psychopath")),
        Theme("Máfia e cartéis", listOf("mafia", "gangster", "organized crime", "drug cartel", "drug trafficking", "yakuza")),
        Theme("Artes marciais", listOf("martial arts", "kung fu", "karate")),
        Theme("Sobrevivência", listOf("survival", "stranded", "plane crash", "lost at sea")),
        Theme("Catástrofes", listOf("natural disaster", "disaster", "earthquake", "tsunami", "volcano", "asteroid", "meteor")),
        Theme("Sobrenatural e possessão", listOf("supernatural", "possession", "demonic possession", "exorcism", "demon", "ghost", "haunted house", "paranormal")),
        Theme("Tribunal", listOf("courtroom", "lawyer", "trial", "courtroom drama")),
        Theme("Esportes", listOf("sports", "boxing", "football (soccer)", "soccer", "basketball", "baseball", "american football", "boxer", "olympic games")),
        Theme("Velocidade e carros", listOf("car race", "street racing", "race car", "car chase", "formula 1", "racing")),
        Theme("Natal", listOf("christmas", "santa claus", "christmas eve")),
        Theme("Adolescentes e escola", listOf("high school", "teenager", "coming of age", "teen movie", "teen drama")),
        Theme("Animais", listOf("dog", "cat", "talking animal", "animal attack", "horse")),
        Theme("Militares e guerra", listOf("world war ii", "world war i", "vietnam war", "military", "soldier", "navy seal", "special forces")),
        Theme("Piratas e mar", listOf("pirate", "submarine", "shipwreck", "sea")),
        Theme("Magia e bruxaria", listOf("magic", "witch", "wizard", "sorcery", "witchcraft")),
        Theme("Psicológicos e reviravoltas", listOf("psychological thriller", "twist ending", "mind-bending", "psychological")),
        Theme("Comédia romântica", emptyList()),
    )

    fun forTitle(kind: Kind, info: TmdbInfo?, catNames: Collection<String>, genres: Set<String>): Set<String> {
        val out = linkedSetOf<String>()
        val cats = catNames.joinToString(" ") { " " + norm(it) + " " }
        if (info != null && info.id > 0) {
            val kws = info.keywords.map { " " + it.lowercase() + " " }
            for (t in all) {
                if (t.terms.any { term -> kws.any { kw -> kw.contains(" $term ") } }) out.add(t.name)
            }
            if (info.collection != null) out.add("Sagas e franquias")
            if (info.lang == "pt" || "BR" in info.countries) out.add("Nacionais")
            if (info.lang == "ko" && kind == Kind.SERIES) out.add("Doramas")
            if (info.lang == "ja" && "Animação" in genres) out.add("Anime")
            if (info.lang == "tr" && kind == Kind.SERIES) out.add("Novelas turcas")
        }
        if ("Comédia" in genres && "Romance" in genres) out.add("Comédia romântica")
        if (cats.contains(" nacion") || cats.contains(" brasil")) out.add("Nacionais")
        if (cats.contains(" dorama") || cats.contains(" k drama")) out.add("Doramas")
        if (cats.contains(" anime")) out.add("Anime")
        if (cats.contains(" turc")) out.add("Novelas turcas")
        return out
    }
}
