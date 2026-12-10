package com.fadiga.cinetv.data

/**
 * Catálogo de demonstração (para prints e testes sem lista).
 * Com chave do TMDB, as capas e dados reais são buscados normalmente;
 * sem ela, usa as notas/gêneros abaixo.
 */
object DemoData {
    private class M(
        val name: String, val year: Int, val genres: List<Int>, val vote: Double, val votes: Int, val pop: Double,
        val kws: List<String> = emptyList(), val cat: String = "", val lang: String = "en", val col: String? = null,
        val runtime: Int = 120, val imdb: Double? = null, val plot: String = "",
    )

    private val movies = listOf(
        M("Duna: Parte Dois", 2024, listOf(878, 12), 8.1, 6500, 320.0, listOf("desert", "space opera", "messiah"), "LANÇAMENTOS", col = "Duna - Coleção", runtime = 166, imdb = 8.5,
            plot = "Paul Atreides se une a Chani e aos Fremen enquanto busca vingança contra os conspiradores que destruíram sua família."),
        M("Interestelar", 2014, listOf(12, 18, 878), 8.4, 36000, 180.0, listOf("space travel", "time travel", "black hole", "astronaut"), "FICÇÃO", runtime = 169, imdb = 8.7,
            plot = "Um grupo de exploradores viaja por um buraco de minhoca em busca de um novo lar para a humanidade."),
        M("A Chegada", 2016, listOf(18, 878, 9648), 7.6, 18000, 60.0, listOf("alien", "first contact"), "FICÇÃO", runtime = 116, imdb = 7.9,
            plot = "Uma linguista é recrutada para se comunicar com visitantes alienígenas que pousaram na Terra."),
        M("Contato", 1997, listOf(18, 878, 9648), 7.4, 4500, 35.0, listOf("alien", "first contact"), "FICÇÃO", runtime = 150, imdb = 7.5),
        M("De Volta para o Futuro", 1985, listOf(12, 35, 878), 8.3, 20000, 70.0, listOf("time travel", "time machine"), "FICÇÃO", col = "De Volta para o Futuro - Coleção", runtime = 116, imdb = 8.5),
        M("Tenet", 2020, listOf(28, 53, 878), 7.2, 10000, 60.0, listOf("time travel", "espionage"), "AÇÃO", runtime = 150, imdb = 7.3),
        M("Matrix", 1999, listOf(28, 878), 8.2, 26000, 90.0, listOf("artificial intelligence", "dystopia", "cyborg"), "FICÇÃO", col = "Matrix - Coleção", runtime = 136, imdb = 8.7),
        M("Alien, o Oitavo Passageiro", 1979, listOf(27, 878), 8.2, 15000, 60.0, listOf("alien", "spacecraft", "outer space"), "TERROR", col = "Alien - Coleção", runtime = 117, imdb = 8.5),
        M("Alien: Romulus", 2024, listOf(27, 878), 7.2, 3200, 200.0, listOf("alien", "space station"), "LANÇAMENTOS", col = "Alien - Coleção", runtime = 119, imdb = 7.1),
        M("Gravidade", 2013, listOf(878, 53, 18), 7.2, 15000, 40.0, listOf("outer space", "astronaut", "survival"), "FICÇÃO", runtime = 91, imdb = 7.7),
        M("O Exterminador do Futuro 2", 1991, listOf(28, 53, 878), 8.1, 13000, 55.0, listOf("time travel", "cyborg", "robot"), "AÇÃO", runtime = 137, imdb = 8.6),
        M("Ex Machina", 2015, listOf(18, 878), 7.5, 14000, 35.0, listOf("artificial intelligence", "robot", "android"), "FICÇÃO", runtime = 108, imdb = 7.7),
        M("Distrito 9", 2009, listOf(878), 7.4, 9000, 30.0, listOf("alien", "dystopia"), "FICÇÃO", runtime = 112, imdb = 7.9),
        M("No Limite do Amanhã", 2014, listOf(28, 878), 7.6, 14000, 50.0, listOf("alien", "time loop", "military"), "AÇÃO", runtime = 113, imdb = 7.9),
        M("Invasão Alienígena Z", 2023, listOf(878), 3.9, 40, 4.0, listOf("alien invasion"), "FICÇÃO", runtime = 85, imdb = 3.1),
        M("Viajantes do Tempo Perdido", 2022, listOf(878), 4.2, 25, 2.0, listOf("time travel"), "FICÇÃO", runtime = 88),
        M("Oppenheimer", 2023, listOf(18, 36), 8.1, 9500, 120.0, listOf("based on true story", "biography", "world war ii"), "DRAMA", runtime = 181, imdb = 8.3),
        M("John Wick 4: Baba Yaga", 2023, listOf(28, 53, 80), 7.7, 6000, 110.0, listOf("hitman", "martial arts"), "AÇÃO", col = "John Wick - Coleção", runtime = 169, imdb = 7.6),
        M("Top Gun: Maverick", 2022, listOf(28, 18), 8.2, 9000, 80.0, listOf("military"), "AÇÃO", runtime = 131, imdb = 8.2),
        M("Missão: Impossível – Acerto de Contas", 2023, listOf(28, 53), 7.5, 3800, 70.0, listOf("spy", "secret agent", "espionage"), "AÇÃO", runtime = 163, imdb = 7.7),
        M("Mad Max: Estrada da Fúria", 2015, listOf(28, 12, 878), 7.6, 22000, 60.0, listOf("post-apocalyptic future", "dystopia", "car chase"), "AÇÃO", runtime = 120, imdb = 8.1),
        M("Velozes e Furiosos 10", 2023, listOf(28, 80, 53), 7.0, 4500, 140.0, listOf("street racing", "heist"), "AÇÃO", col = "Velozes e Furiosos - Coleção", runtime = 141, imdb = 5.7),
        M("Gladiador II", 2024, listOf(28, 12, 18), 6.8, 3000, 250.0, emptyList(), "LANÇAMENTOS", runtime = 148, imdb = 6.5),
        M("Deadpool & Wolverine", 2024, listOf(28, 35, 878), 7.7, 6000, 300.0, listOf("superhero", "based on comic"), "LANÇAMENTOS", runtime = 128, imdb = 7.6),
        M("Divertida Mente 2", 2024, listOf(16, 10751, 12, 35), 7.6, 5000, 280.0, emptyList(), "LANÇAMENTOS", runtime = 96, imdb = 7.6),
        M("Moana 2", 2024, listOf(16, 12, 10751, 35), 7.0, 1200, 400.0, emptyList(), "LANÇAMENTOS", runtime = 100, imdb = 6.8),
        M("Robô Selvagem", 2024, listOf(16, 878, 10751), 8.3, 4500, 220.0, listOf("robot", "dog"), "LANÇAMENTOS", runtime = 102, imdb = 8.2),
        M("Wicked", 2024, listOf(18, 10749, 14), 7.2, 1500, 260.0, listOf("magic", "witch", "musical"), "LANÇAMENTOS", runtime = 160, imdb = 7.5),
        M("Coringa: Delírio a Dois", 2024, listOf(18, 80, 53), 5.6, 2500, 150.0, emptyList(), "LANÇAMENTOS", runtime = 138, imdb = 5.2),
        M("Ainda Estou Aqui", 2024, listOf(18, 36), 8.0, 1500, 160.0, listOf("based on true story"), "NACIONAIS", lang = "pt", runtime = 137, imdb = 8.2,
            plot = "Rio de Janeiro, anos 70: a vida de Eunice Paiva muda para sempre após um ato violento da ditadura."),
        M("Cidade de Deus", 2002, listOf(80, 18), 8.4, 7000, 40.0, listOf("organized crime", "drug trafficking"), "NACIONAIS", lang = "pt", runtime = 130, imdb = 8.6),
        M("Tropa de Elite", 2007, listOf(28, 80, 18), 8.0, 2500, 25.0, emptyList(), "NACIONAIS", lang = "pt", runtime = 115, imdb = 8.0),
        M("O Auto da Compadecida", 2000, listOf(35, 14), 8.3, 1200, 20.0, emptyList(), "NACIONAIS", lang = "pt", runtime = 104, imdb = 8.5),
        M("Se Beber, Não Case!", 2009, listOf(35), 7.3, 15000, 40.0, emptyList(), "COMÉDIA", col = "Se Beber, Não Case! - Coleção", runtime = 100, imdb = 7.7),
        M("Superbad: É Hoje", 2007, listOf(35), 7.2, 7500, 25.0, listOf("high school", "teenager"), "COMÉDIA", runtime = 113, imdb = 7.6),
        M("Uma Comédia Qualquer", 2021, listOf(35), 3.5, 30, 3.0, emptyList(), "COMÉDIA", runtime = 90),
        M("Questão de Tempo", 2013, listOf(35, 18, 14, 10749), 7.9, 8000, 35.0, listOf("time travel"), "ROMANCE", runtime = 123, imdb = 7.8),
        M("Invocação do Mal", 2013, listOf(27, 53, 9648), 7.5, 11000, 70.0, listOf("haunted house", "demonic possession", "paranormal"), "TERROR", col = "Invocação do Mal - Coleção", runtime = 112, imdb = 7.5),
        M("Hereditário", 2018, listOf(27, 9648, 53), 7.3, 8000, 40.0, listOf("supernatural", "demon"), "TERROR", runtime = 127, imdb = 7.3),
        M("Corra!", 2017, listOf(9648, 53, 27), 7.6, 16000, 40.0, listOf("psychological thriller", "twist ending"), "TERROR", runtime = 104, imdb = 7.8),
        M("Um Lugar Silencioso", 2018, listOf(27, 18, 878), 7.4, 13000, 45.0, listOf("alien", "survival", "monster"), "TERROR", runtime = 90, imdb = 7.5),
        M("Invasão Zumbi", 2016, listOf(27, 28, 53), 7.6, 5000, 30.0, listOf("zombie"), "TERROR", runtime = 118, imdb = 7.6),
        M("Parasita", 2019, listOf(35, 53, 18), 8.5, 18000, 60.0, emptyList(), "DRAMA", lang = "ko", runtime = 132, imdb = 8.5),
        M("Clube da Luta", 1999, listOf(18), 8.4, 29000, 70.0, listOf("psychological", "twist ending"), "DRAMA", runtime = 139, imdb = 8.8),
        M("O Poderoso Chefão", 1972, listOf(18, 80), 8.7, 20000, 90.0, listOf("mafia", "organized crime"), "DRAMA", col = "O Poderoso Chefão - Coleção", runtime = 175, imdb = 9.2),
        M("Um Sonho de Liberdade", 1994, listOf(18, 80), 8.7, 27000, 90.0, emptyList(), "DRAMA", runtime = 142, imdb = 9.3),
        M("Titanic", 1997, listOf(18, 10749), 7.9, 25000, 90.0, listOf("shipwreck"), "ROMANCE", runtime = 194, imdb = 7.9),
        M("Shrek", 2001, listOf(16, 35, 12, 10751, 14), 7.7, 17000, 80.0, emptyList(), "INFANTIL", col = "Shrek - Coleção", runtime = 90, imdb = 7.9),
        M("Viva: A Vida é uma Festa", 2017, listOf(16, 10751, 14), 8.2, 19000, 60.0, emptyList(), "INFANTIL", runtime = 105, imdb = 8.4),
        M("A Viagem de Chihiro", 2001, listOf(16, 10751, 14), 8.5, 16000, 70.0, listOf("magic"), "INFANTIL", lang = "ja", runtime = 125, imdb = 8.6),
        M("O Senhor dos Anéis: A Sociedade do Anel", 2001, listOf(12, 14, 28), 8.4, 25000, 90.0, listOf("magic", "wizard"), "AVENTURA", col = "O Senhor dos Anéis - Coleção", runtime = 179, imdb = 8.9),
        M("Vingadores: Ultimato", 2019, listOf(12, 878, 28), 8.2, 25000, 120.0, listOf("superhero", "based on comic", "time travel"), "AÇÃO", col = "Vingadores - Coleção", runtime = 181, imdb = 8.4),
        M("Homem-Aranha: Através do Aranhaverso", 2023, listOf(16, 28, 12, 878), 8.4, 6500, 120.0, listOf("superhero"), "INFANTIL", runtime = 140, imdb = 8.5),
        M("O Lobo de Wall Street", 2013, listOf(80, 18, 35), 8.0, 23000, 70.0, listOf("based on true story", "biography"), "DRAMA", runtime = 180, imdb = 8.2),
        M("Onze Homens e um Segredo", 2001, listOf(53, 80), 7.5, 11000, 40.0, listOf("heist", "con artist"), "AÇÃO", runtime = 116, imdb = 7.7),
        M("Ilha do Medo", 2010, listOf(18, 53, 9648), 8.2, 23000, 50.0, listOf("twist ending", "psychological thriller"), "SUSPENSE", runtime = 138, imdb = 8.2),
        M("1917", 2019, listOf(10752, 18, 28), 8.0, 13000, 45.0, listOf("world war i", "soldier"), "GUERRA", runtime = 119, imdb = 8.2),
        M("O Resgate do Soldado Ryan", 1998, listOf(18, 36, 10752), 8.2, 16000, 60.0, listOf("world war ii", "soldier"), "GUERRA", runtime = 169, imdb = 8.6),
    )

    private val series = listOf(
        M("Stranger Things", 2016, listOf(18, 10765, 9648), 8.6, 18000, 200.0, listOf("supernatural", "teenager"), "SÉRIES NETFLIX", imdb = 8.7),
        M("Dark", 2017, listOf(80, 18, 9648, 10765), 8.4, 7000, 80.0, listOf("time travel", "time loop"), "SÉRIES NETFLIX", lang = "de", imdb = 8.7),
        M("Round 6", 2021, listOf(10759, 9648, 18), 7.8, 15000, 150.0, listOf("survival"), "DORAMAS", lang = "ko", imdb = 8.0),
        M("Pousando no Amor", 2019, listOf(35, 18), 8.7, 1500, 60.0, emptyList(), "DORAMAS", lang = "ko", imdb = 8.7),
        M("The Last of Us", 2023, listOf(18), 8.6, 6000, 300.0, listOf("zombie", "post-apocalyptic future"), "SÉRIES HBO", imdb = 8.7),
        M("Breaking Bad", 2008, listOf(18, 80), 8.9, 14000, 300.0, listOf("drug trafficking"), "SÉRIES", imdb = 9.5),
        M("The Boys", 2019, listOf(10765, 10759), 8.5, 11000, 250.0, listOf("superhero"), "SÉRIES", imdb = 8.6),
        M("Ruptura", 2022, listOf(18, 9648, 10765), 8.4, 2000, 120.0, listOf("psychological"), "SÉRIES", imdb = 8.7),
        M("A Casa do Dragão", 2022, listOf(10765, 18, 10759), 8.4, 4500, 200.0, listOf("magic", "dragon"), "SÉRIES HBO", imdb = 8.3),
        M("Avenida Brasil", 2012, listOf(10766, 18), 8.0, 300, 20.0, emptyList(), "NOVELAS", lang = "pt", imdb = 8.1),
        M("Mania de Você", 2024, listOf(10766), 7.5, 80, 30.0, emptyList(), "NOVELAS", lang = "pt"),
        M("Senna", 2024, listOf(18), 7.6, 300, 60.0, listOf("based on true story", "formula 1", "racing"), "NACIONAIS", lang = "pt", imdb = 7.4),
        M("Arcane", 2021, listOf(16, 10765, 10759), 8.7, 5000, 120.0, emptyList(), "ANIMES E DESENHOS", imdb = 9.0),
        M("One Piece", 1999, listOf(16, 10759, 35), 8.7, 4800, 150.0, emptyList(), "ANIMES E DESENHOS", lang = "ja", imdb = 9.0),
        M("The Office", 2005, listOf(35), 8.6, 4000, 200.0, emptyList(), "SÉRIES", imdb = 9.0),
        M("Força de Mulher", 2017, listOf(18), 8.0, 400, 25.0, emptyList(), "NOVELAS TURCAS", lang = "tr"),
    )

    private val liveCats = listOf("ABERTOS", "ESPORTES", "FILMES E SÉRIES", "NOTÍCIAS", "INFANTIL", "DOCUMENTÁRIOS", "REGIONAIS", "ADULTOS +18", "CANAIS CANADÁ", "CANAIS ITÁLIA", "LATINO", "24 HORAS")
    private val live = listOf(
        "GLOBO SP FHD" to 0, "GLOBO SP HD" to 0, "GLOBO RJ HD" to 0, "SBT SP FHD" to 0, "SBT RJ HD" to 0,
        "RECORD SP FHD" to 0, "RECORD RJ" to 0, "BAND SP FHD" to 0, "BAND MG" to 0, "REDETV FHD" to 0, "TV CULTURA HD" to 0,
        "ESPN FHD" to 1, "ESPN 4K" to 1, "SPORTV FHD" to 1, "SPORTV 2 FHD" to 1, "PREMIERE CLUBES FHD" to 1,
        "HBO FHD" to 2, "HBO 4K" to 2, "HBO 2 HD" to 2, "TELECINE PIPOCA 4K" to 2, "TELECINE PREMIUM FHD" to 2, "TELECINE ACTION FHD" to 2, "WARNER CHANNEL HD" to 2,
        "GLOBONEWS FHD" to 3, "CNN BRASIL FHD" to 3, "CARTOON NETWORK HD" to 4, "DISNEY CHANNEL HD" to 4,
        "DISCOVERY CHANNEL FHD" to 5, "NATIONAL GEOGRAPHIC HD" to 5, "EPTV CAMPINAS HD" to 6, "RBS TV PORTO ALEGRE" to 6,
        "TV BAHIA SALVADOR HD" to 6, "GLOBO NORDESTE HD" to 6,
        "GLOBO CENTRO OESTE HD" to 6, "EPTV RIBEIRAO PRETO HD" to 6, "TV GAZETA HD" to 0, "TV BRASIL HD" to 0, "VENUS XXX" to 7, "PRIVATE HOT" to 7,
        "CBC TORONTO" to 8, "CTV CANADA" to 8, "RAI 1" to 9, "CANALE 5" to 9, "TELEMUNDO" to 10,
        "24H SIMPSONS" to 11, "24H TODO MUNDO ODEIA O CHRIS" to 11, "24H CHAVES" to 11,
    )

    fun catalog(): Pair<CatalogCache, Map<String, TmdbInfo>> {
        val now = System.currentTimeMillis() / 1000
        val vodCatNames = (movies.map { it.cat } + "ADULTOS XXX").distinct()
        val vodCats = vodCatNames.mapIndexed { i, n -> Category("v$i", n) }
        val serCatNames = series.map { it.cat }.distinct()
        val serCats = serCatNames.mapIndexed { i, n -> Category("s$i", n) }
        val infos = HashMap<String, TmdbInfo>()
        var id = 1
        val vod = mutableListOf<VodRaw>()
        movies.forEachIndexed { idx, m ->
            val tid = 900000 + idx
            infos["mid:$tid"] = info(tid, "movie", m)
            val cat = "v" + vodCatNames.indexOf(m.cat)
            val added = now - idx * 3600L * 7
            val versions = when {
                idx == 0 -> listOf("${m.name} (${m.year}) 4K", "${m.name} (${m.year}) FHD", "${m.name} (${m.year}) [L]")
                idx % 4 == 0 -> listOf("${m.name} (${m.year})", "${m.name} (${m.year}) [L]")
                else -> listOf("${m.name} (${m.year})")
            }
            versions.forEach { v -> vod += VodRaw(id++, v, null, cat, "mp4", added, tid, m.vote) }
        }
        val adultCat = "v" + vodCatNames.indexOf("ADULTOS XXX")
        repeat(4) { vod += VodRaw(id++, "Conteúdo adulto ${it + 1}", null, adultCat, "mp4", now) }
        val ser = series.mapIndexed { idx, m ->
            val tid = 950000 + idx
            infos["sid:$tid"] = info(tid, "tv", m)
            SeriesRaw(5000 + idx, m.name, null, "s" + serCatNames.indexOf(m.cat), now - idx * 5000L, tid, m.vote, null, null, m.year)
        }
        val lc = liveCats.mapIndexed { i, n -> Category("l$i", n) }
        val lv = live.mapIndexed { i, (n, c) -> LiveRaw(8000 + i, n, null, "l$c", null, i + 1) }
        return CatalogCache(System.currentTimeMillis(), vodCats, serCats, lc, vod, ser, lv) to infos
    }

    fun omdb(): Map<String, OmdbInfo> {
        val out = HashMap<String, OmdbInfo>()
        (movies + series).forEachIndexed { i, m ->
            val imdb = m.imdb ?: return@forEachIndexed
            out["tt9$i"] = OmdbInfo(
                imdb = imdb, imdbVotes = m.votes * 40, rotten = (imdb * 11).toInt().coerceAtMost(99),
                metacritic = (imdb * 9).toInt(), fetchedAt = System.currentTimeMillis(),
            )
        }
        return out
    }

    private fun info(id: Int, type: String, m: M): TmdbInfo {
        val i = (movies + series).indexOf(m)
        return TmdbInfo(
            id = id, type = type, title = m.name, originalTitle = "", overview = m.plot,
            year = m.year, vote = m.vote, votes = m.votes, popularity = m.pop, genreIds = m.genres, keywords = m.kws,
            runtime = m.runtime, lang = m.lang, countries = if (m.lang == "pt") listOf("BR") else emptyList(),
            collection = m.col, imdbId = if (m.imdb != null) "tt9$i" else null, fetchedAt = System.currentTimeMillis(),
        )
    }

    /** Episódios de exemplo (2 temporadas) para os prints. */
    fun episodes(seriesId: Int): List<Episode> {
        val idx = seriesId - 5000
        val name = series.getOrNull(idx)?.name ?: "Série"
        val names = listOf("Piloto", "O começo", "Passado e Presente", "Duplo jogo", "Verdades", "O fim do ciclo", "Recomeço", "Sem volta")
        return (1..2).flatMap { s ->
            (1..8).map { e ->
                val id = if (name == "Dark" && s == 1 && e == 3) "demo-dark" else "demo-$seriesId-$s-$e"
                Episode(
                    id = id, season = s, num = e, title = "$name - S0${s}E0$e - ${names[e - 1]}", ext = "mp4",
                    plot = "Episódio $e da temporada $s de $name. Novas pistas mudam o rumo da história e os personagens precisam decidir em quem confiar.",
                    image = null, durationSecs = (42 + (e * 3) % 15) * 60,
                )
            }
        }
    }

    /** Programação de exemplo: blocos de 30 a 90 min a partir da hora atual. */
    fun epg(streamId: Int): List<EpgEntry> {
        val shows = listOf(
            "Jornal da Manhã", "Mais Você", "Encontro", "Jornal Hoje", "Sessão da Tarde", "Novela das Seis",
            "Telejornal Local", "Novela das Sete", "Jornal Nacional", "Futebol ao vivo", "Filme da Noite", "Programa de Auditório",
            "Documentário", "Desenho animado", "Esporte Espetacular", "Reportagem especial",
        )
        val now = System.currentTimeMillis()
        val slot = 30 * 60_000L
        var t = now - (now % slot) - slot * ((streamId % 3))
        val out = mutableListOf<EpgEntry>()
        var i = streamId
        while (t < now + 4 * 3_600_000L) {
            val len = slot * (1 + (i % 3))
            val title = shows[(i * 7) % shows.size]
            out += EpgEntry(title, t, t + len, "$title: programação de exemplo para demonstração do guia.")
            t += len; i++
        }
        return out
    }
}
