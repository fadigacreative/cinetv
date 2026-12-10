package com.fadiga.cinetv.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.MessageDigest

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("cinetv", Context.MODE_PRIVATE)

    private fun str(k: String, def: String = "") = sp.getString(k, def) ?: def
    private fun putStr(k: String, v: String) = sp.edit().putString(k, v).apply()

    // ---- segredos (senha e chaves): criptografados com uma chave do Android Keystore ----
    private val secretCache = HashMap<String, String>()

    @Synchronized
    private fun secret(k: String): String = secretCache.getOrPut(k) {
        val raw = str(k)
        when {
            raw.isBlank() -> ""
            raw.startsWith(Crypto.PREFIX) -> Crypto.dec(raw) ?: ""
            else -> raw.also { putSecret(k, it) } // valor antigo em texto puro: migra
        }
    }

    @Synchronized
    private fun putSecret(k: String, v: String) {
        secretCache[k] = v
        putStr(k, if (v.isBlank()) "" else Crypto.enc(v) ?: v)
    }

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
        get() = secret("pass")
        set(v) = putSecret("pass", v)

    var tmdbKeyCustom: String
        get() = secret("tmdbKey")
        set(v) = putSecret("tmdbKey", v)
    val tmdbKey: String get() = tmdbKeyCustom

    var geminiKeyCustom: String
        get() = secret("geminiKey")
        set(v) = putSecret("geminiKey", v)
    val geminiKey: String get() = geminiKeyCustom

    var omdbKeyCustom: String
        get() = secret("omdbKey")
        set(v) = putSecret("omdbKey", v)
    val omdbKey: String get() = omdbKeyCustom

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

    /** prévia do canal focado na TV ao vivo (desligada por padrão para poupar a rede) */
    var livePreview: Boolean
        get() = sp.getBoolean("livePreview", false)
        set(v) = sp.edit().putBoolean("livePreview", v).apply()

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

/** AES-GCM com chave guardada no Android Keystore (não sai do aparelho). */
private object Crypto {
    const val PREFIX = "v1:"
    private const val ALIAS = "cinetv_prefs"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun enc(plain: String): String? = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        PREFIX + Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(out, Base64.NO_WRAP)
    }.getOrNull()

    fun dec(s: String): String? = runCatching {
        val parts = s.removePrefix(PREFIX).split(':')
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()
}
