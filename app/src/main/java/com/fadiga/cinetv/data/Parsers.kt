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
