package com.fadiga.cinetv.data

object TitleParser {
    data class Parsed(val title: String, val norm: String, val year: Int?, val quality: String?, val audio: String?)

    private val yearParen = Regex("""[(\[]\s*((?:19|20)\d{2})\s*[)\]]""")
    private val yearDash = Regex("""\s[-|–]\s*((?:19|20)\d{2})\s*$""")
    private val q4k = Regex("""\b(4K|UHD|2160P?)\b""")
    private val qFhd = Regex("""\b(FHD|FULL\s?HD|1080P?)\b""")
    private val qHd = Regex("""\b(HD|720P?)\b""")
    private val qSd = Regex("""\bSD\b""")
    private val leg = Regex("""\b(LEG|LEGENDADO|LEGENDADA|SUB|SUBS)\b""")
    private val dub = Regex("""\b(DUB|DUBLADO|DUBLADA|DUAL|NACIONAL)\b""")
    private val junk = Regex(
        """\b(4K|UHD|2160P?|FHD|FULL\s?HD|1080P?|720P?|HD|SD|HDR10?|HDR|DV|HEVC|H\.?265|H\.?264|X265|X264|DUB|DUBLADO|DUBLADA|LEG|LEGENDADO|LEGENDADA|DUAL|AUDIO|ÁUDIO|NACIONAL|CINEMA|TS|CAM|HDCAM|WEB-?DL|BLURAY|BRRIP|WEBRIP)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val prefix = Regex("""^\s*(\|?[A-Z]{2}\|?\s*[:|\-]\s*|\[[^\]]*]\s*)+""")

    fun parse(raw: String): Parsed {
        val upper = raw.uppercase()
        val quality = when {
            q4k.containsMatchIn(upper) -> "4K"
            qFhd.containsMatchIn(upper) -> "FHD"
            qHd.containsMatchIn(upper) -> "HD"
            qSd.containsMatchIn(upper) -> "SD"
            else -> null
        }
        val audio = when {
            upper.contains("[L]") || upper.contains("(L)") || leg.containsMatchIn(upper) -> "LEG"
            dub.containsMatchIn(upper) -> "DUB"
            else -> null
        }
        var s = raw
        var year: Int? = null
        yearParen.find(s)?.let { year = it.groupValues[1].toInt(); s = s.removeRange(it.range) }
        if (year == null) yearDash.find(s)?.let { year = it.groupValues[1].toInt(); s = s.removeRange(it.range) }
        s = s.replace(prefix, "")
        s = s.replace(Regex("""\[[^\]]*]"""), " ")
        s = s.replace(Regex("""\((?:[^)]*)\)""")) { m ->
            if (junk.containsMatchIn(m.value) || m.value.length <= 4) " " else m.value
        }
        s = s.replace(junk, " ")
        s = s.replace(Regex("""[|_]+"""), " ")
        s = s.replace(Regex("""\s+"""), " ").trim().trim('-', '–', ':', '.', ' ')
        if (s.isBlank()) s = raw.trim()
        return Parsed(s, norm(s), year, quality, audio)
    }
}

object ChannelParser {
    data class Parsed(val base: String, val key: String, val quality: String?)

    private val tokens = Regex(
        """\b(4K|UHD|FHD|FULL\s?HD|HD|SD|HEVC|H\.?265|H265|ALT|ALTERNATIVO|BACKUP|\d{3,4}P|¹|²|³)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(raw: String): Parsed {
        val p = TitleParser.parse(raw)
        var s = raw.replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""[¹²³⁴]"""), " ")
            .replace(tokens, " ")
            .replace(Regex("""^\s*(BR|PT)\s*[:|\-]\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[|]+"""), " ")
            .replace(Regex("""\s+"""), " ").trim().trim('-', ':', ' ')
        if (s.isBlank()) s = raw.trim()
        return Parsed(s, norm(s), p.quality)
    }
}

object Adult {
    private val re = Regex(
        """\b(adult|adulto|adultos|adultas|xxx|porn|porno|pornô|erotic|erotico|eroticos|sexy|sex|hot|hots|playboy|venus|sextreme|brazzers|private|hentai|onlyfans|18 anos)\b"""
    )

    fun isAdult(name: String?): Boolean {
        if (name == null) return false
        if (name.contains("+18") || name.contains("18+") || name.contains("[18]")) return true
        return re.containsMatchIn(norm(name))
    }
}

object Region {
    val states = linkedMapOf(
        "AC" to "Acre", "AL" to "Alagoas", "AP" to "Amapá", "AM" to "Amazonas", "BA" to "Bahia",
        "CE" to "Ceará", "DF" to "Distrito Federal", "ES" to "Espírito Santo", "GO" to "Goiás",
        "MA" to "Maranhão", "MT" to "Mato Grosso", "MS" to "Mato Grosso do Sul", "MG" to "Minas Gerais",
        "PA" to "Pará", "PB" to "Paraíba", "PR" to "Paraná", "PE" to "Pernambuco", "PI" to "Piauí",
        "RJ" to "Rio de Janeiro", "RN" to "Rio Grande do Norte", "RS" to "Rio Grande do Sul",
        "RO" to "Rondônia", "RR" to "Roraima", "SC" to "Santa Catarina", "SP" to "São Paulo",
        "SE" to "Sergipe", "TO" to "Tocantins",
    )

    // ordem importa: nomes compostos antes dos simples
    private val cities = listOf(
        // afiliadas e macro-regiões (antes das cidades)
        "sul de minas" to "MG", "globo minas" to "MG", "inter tv" to "RJ", "tv integracao" to "MG",
        "rio sul" to "RJ", "rbs" to "RS", "nsc" to "SC", "rpc" to "PR", "tv bahia" to "BA",
        "tv anhanguera" to "GO", "verdes mares" to "CE", "tv mirante" to "MA", "tv liberal" to "PA",
        "tv clube" to "PI", "cabo branco" to "PB", "asa branca" to "PE", "rede amazonica" to "AM",
        "centro america" to "MT", "tv morena" to "MS", "tv sergipe" to "SE", "gazeta alagoas" to "AL",
        "tv gazeta es" to "ES", "eptv" to "SP", "tv tem" to "SP", "vanguarda" to "SP", "tv tribuna" to "SP",
        "tv fronteira" to "SP", "tv diario" to "SP",
        "nordeste" to "NE", "centro oeste" to "CO", "norte" to "NO", "amazonia" to "NO",
        "rio grande do sul" to "RS", "rio grande do norte" to "RN", "rio de janeiro" to "RJ",
        "rio branco" to "AC", "sao paulo" to "SP", "belo horizonte" to "MG", "porto alegre" to "RS",
        "campo grande" to "MS", "joao pessoa" to "PB", "sao luis" to "MA", "porto velho" to "RO",
        "boa vista" to "RR", "juiz de fora" to "MG", "ribeirao preto" to "SP", "sao jose do rio preto" to "SP",
        "presidente prudente" to "SP", "rio" to "RJ", "bh" to "MG", "brasilia" to "DF", "campinas" to "SP",
        "sorocaba" to "SP", "bauru" to "SP", "santos" to "SP", "salvador" to "BA", "recife" to "PE",
        "fortaleza" to "CE", "curitiba" to "PR", "londrina" to "PR", "maringa" to "PR", "goiania" to "GO",
        "manaus" to "AM", "belem" to "PA", "florianopolis" to "SC", "floripa" to "SC", "joinville" to "SC",
        "vitoria" to "ES", "cuiaba" to "MT", "teresina" to "PI", "maceio" to "AL", "aracaju" to "SE",
        "palmas" to "TO", "macapa" to "AP", "uberlandia" to "MG", "poa" to "RS",
    )

    fun detect(name: String): String? {
        val n = " " + norm(name) + " "
        for ((city, uf) in cities) if (n.contains(" $city ")) return uf
        for (t in n.trim().split(' ')) {
            val up = t.uppercase()
            if (up.length == 2 && states.containsKey(up)) return up
        }
        return null
    }
}

/**
 * Canais abertos: uma versão de cada rede, priorizando a região do usuário
 * (para a Globo, a afiliada local: EPTV Campinas/Ribeirão, depois Globo SP).
 */
object OpenTv {
    val networks = listOf("Globo", "SBT", "Record", "Band", "RedeTV!", "Cultura", "Gazeta", "TV Brasil")
    private val globoAff = Regex("""\b(eptv|tv tem|vanguarda|tv tribuna|tv fronteira|tv diario|rbs|nsc|rpc|tv bahia|anhanguera|verdes mares|tv mirante|tv liberal|inter tv|tv integracao|rio sul|tv clube|cabo branco|asa branca|rede amazonica|centro america|tv morena|tv sergipe|gazeta alagoas)\b""")
    private val notOpen = Regex("""\b(news|sports?|esportes?|play|premium|internacional|mundo|music|kids|novelas|series|filmes)\b""")

    fun network(name: String): String? {
        val n = norm(name)
        if (notOpen.containsMatchIn(n) || n.contains("globonews")) return null
        return when {
            Regex("""\bglobo\b""").containsMatchIn(n) || globoAff.containsMatchIn(n) -> "Globo"
            Regex("""\bsbt\b""").containsMatchIn(n) -> "SBT"
            Regex("""\brecord\b""").containsMatchIn(n) -> "Record"
            Regex("""\b(band|bandeirantes)\b""").containsMatchIn(n) -> "Band"
            Regex("""\brede ?tv\b""").containsMatchIn(n) -> "RedeTV!"
            Regex("""\bcultura\b""").containsMatchIn(n) -> "Cultura"
            Regex("""\bgazeta\b""").containsMatchIn(n) -> "Gazeta"
            Regex("""\btv brasil\b""").containsMatchIn(n) -> "TV Brasil"
            else -> null
        }
    }

    private fun rank(net: String, c: Channel, region: String, localGlobo: String): Int {
        val n = norm(c.name)
        if (c.key == localGlobo) return -10
        val other = region.isNotBlank() && c.region != null && c.region != region
        if (other) return 50
        var r = if (c.region == region) 0 else 5
        if (net == "Globo" && region == "SP") r += when {
            "eptv campinas" in n -> -6
            "eptv ribeirao" in n -> -5
            "eptv" in n && "minas" !in n -> -4
            "sao paulo" in n || Regex("""\bsp\b""").containsMatchIn(n) -> -3
            else -> 0
        } else if (region == "SP" && ("sao paulo" in n || Regex("""\bsp\b""").containsMatchIn(n))) r -= 3
        return r
    }

    fun pick(channels: List<Channel>, region: String, localGlobo: String): List<Channel> {
        val byNet = channels.filter { !it.adult }.groupBy { network(it.name) }
        return networks.mapNotNull { net ->
            byNet[net]?.minWithOrNull(compareBy({ rank(net, it, region, localGlobo) }, { it.num }))
                ?.takeIf { rank(net, it, region, localGlobo) < 50 }
        }
    }
}

/** Organização da TV ao vivo: canais principais, internacionais e 24 horas. */
object LiveGroups {
    private val foreign = Regex("""\b(canada|italia|italy|latino|latinos|latam|latin|paraguai|paraguay|portugal|portugues|portuguesa|espanha|spain|espanol|usa|eua|estados unidos|uk|reino unido|argentina|mexico|chile|uruguai|colombia|peru|bolivia|venezuela|equador|franca|france|frances|alemanha|germany|africa|angola|mocambique|arab|arabe|india|turquia|russia|holanda|polonia|internacional|internacionais|international|world)\b""")
    private val h24 = Regex("""\b24\s*(h|hs|hrs|horas)\b|\b24/7\b|\b24 7\b""")

    /** Ordem de prioridade dos canais pagos mais assistidos. */
    private val premium = listOf(
        "hbo", "max", "telecine", "warner", "tnt", "space", "universal", "sony", "axn", "megapix", "paramount",
        "cinemax", "amc", "star channel", "globonews", "cnn brasil", "sportv", "espn", "premiere", "combate",
        "discovery", "national geographic", "nat geo", "history", "multishow", "gnt", "viva", "cartoon", "disney",
    ).map { Regex("""\b${Regex.escape(it)}\b""") }

    fun isForeignCat(name: String) = foreign.containsMatchIn(norm(name))
    fun is24hCat(name: String) = h24.containsMatchIn(norm(name))
    fun is24hName(name: String) = h24.containsMatchIn(norm(name))
    fun isForeignName(name: String) = foreign.containsMatchIn(norm(name))

    /** Canais pagos principais, na ordem de prioridade; a melhor qualidade já vem primeiro em cada canal. */
    fun premium(channels: List<Channel>): List<Channel> {
        val withRank = channels.mapNotNull { c ->
            val n = norm(c.name)
            val r = premium.indexOfFirst { it.containsMatchIn(n) }
            if (r < 0) null else Triple(c, r, n)
        }
        return withRank.sortedWith(compareBy({ it.second }, { if (it.first.variants.any { v -> v.quality == "4K" }) 0 else 1 }, { it.third }))
            .map { it.first }
    }

    /** Ordem de qualidade na TV ao vivo: 4K primeiro. */
    fun rank(q: String?): Int = when (q) { "4K" -> 0; "FHD" -> 1; "HD" -> 2; "SD" -> 3; else -> 4 }
}
