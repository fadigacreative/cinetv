package com.fadiga.cinetv.data

import android.content.Context
import com.fadiga.cinetv.BuildConfig
import java.security.MessageDigest

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("cinetv", Context.MODE_PRIVATE)

    private fun str(k: String, def: String = "") = sp.getString(k, def) ?: def
    private fun putStr(k: String, v: String) = sp.edit().putString(k, v).apply()

    var server1: String
        get() = str("server1", "http://aurasixseven.top")
        set(v) = putStr("server1", v)
    var server2: String
        get() = str("server2", "http://aurasmt.com")
        set(v) = putStr("server2", v)
    var activeServer: String
        get() = str("activeServer")
        set(v) = putStr("activeServer", v)
    var user: String
        get() = str("user")
        set(v) = putStr("user", v)
    var pass: String
        get() = str("pass")
        set(v) = putStr("pass", v)

    var tmdbKeyCustom: String
        get() = str("tmdbKey")
        set(v) = putStr("tmdbKey", v)
    val tmdbKey: String get() = tmdbKeyCustom.ifBlank { BuildConfig.TMDB_KEY }

    var geminiKeyCustom: String
        get() = str("geminiKey")
        set(v) = putStr("geminiKey", v)
    val geminiKey: String get() = geminiKeyCustom.ifBlank { BuildConfig.GEMINI_KEY }

    var omdbKeyCustom: String
        get() = str("omdbKey")
        set(v) = putStr("omdbKey", v)
    val omdbKey: String get() = omdbKeyCustom.ifBlank { BuildConfig.OMDB_KEY }

    var geminiModel: String
        get() = str("geminiModel", "gemini-flash-latest")
        set(v) = putStr("geminiModel", v)

    /** UF para filtrar canais regionais; vazio = todas */
    var region: String
        get() = str("region", "SP")
        set(v) = putStr("region", v)

    /** ts ou m3u8 */
    var liveFormat: String
        get() = str("liveFormat", "ts")
        set(v) = putStr("liveFormat", v)

    /** FHD, 4K, HD */
    var preferredQuality: String
        get() = str("prefQuality", "FHD")
        set(v) = putStr("prefQuality", v)

    /** DUB ou LEG */
    var preferredAudio: String
        get() = str("prefAudio", "DUB")
        set(v) = putStr("prefAudio", v)

    var externalPlayer: Boolean
        get() = sp.getBoolean("externalPlayer", false)
        set(v) = sp.edit().putBoolean("externalPlayer", v).apply()

    var homeMinRating: Float
        get() = sp.getFloat("homeMinRating", 6.0f)
        set(v) = sp.edit().putFloat("homeMinRating", v).apply()

    /** canal (key) escolhido como "minha Globo"; vazio = automático */
    var localGlobo: String
        get() = str("localGlobo")
        set(v) = putStr("localGlobo", v)

    /** categorias da TV ao vivo que o usuário ocultou */
    var hiddenLiveCats: Set<String>
        get() = sp.getStringSet("hiddenLiveCats", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("hiddenLiveCats", v).apply()

    var pinHash: String
        get() = str("pinHash")
        set(v) = putStr("pinHash", v)

    var aiPicks: String
        get() = str("aiPicks")
        set(v) = putStr("aiPicks", v)

    val configured: Boolean get() = server1.isNotBlank() && user.isNotBlank() && pass.isNotBlank()

    fun checkPin(pin: String) = pinHash.isNotBlank() && pinHash == hash(pin)
    fun setPin(pin: String) { pinHash = hash(pin) }

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("cinetv:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
}
