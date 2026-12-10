package com.fadiga.cinetv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.text.Normalizer
import java.util.concurrent.TimeUnit

const val PLAYER_UA = "VLC/3.0.20 LibVLC/3.0.20"

val AppJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
    encodeDefaults = false
}

class HttpException(val code: Int, message: String) : IOException(message)

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url).header("User-Agent", PLAYER_UA)
            headers.forEach { (k, v) -> b.header(k, v) }
            client.newCall(b.build()).execute().use { r ->
                val body = r.body?.string() ?: ""
                if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code}")
                body
            }
        }

    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url)
                .post(json.toRequestBody("application/json".toMediaType()))
            headers.forEach { (k, v) -> b.header(k, v) }
            client.newCall(b.build()).execute().use { r ->
                val body = r.body?.string() ?: ""
                if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code}: ${body.take(300)}")
                body
            }
        }
}

fun JsonElement?.obj(): JsonObject? = this as? JsonObject
fun JsonElement?.arr(): JsonArray? = this as? JsonArray

fun JsonObject.s(key: String): String? {
    val e = this[key] ?: return null
    if (e is JsonNull) return null
    val v = (e as? JsonPrimitive)?.contentOrNull ?: return null
    return v.takeIf { it.isNotBlank() && it != "null" }
}

fun JsonObject.i(key: String): Int? = s(key)?.trim()?.toDoubleOrNull()?.toInt()
fun JsonObject.l(key: String): Long? = s(key)?.trim()?.toDoubleOrNull()?.toLong()
fun JsonObject.d(key: String): Double? = s(key)?.trim()?.replace(',', '.')?.toDoubleOrNull()

/** minúsculas, sem acentos, só letras/números separados por espaço */
fun norm(s: String): String {
    val n = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
    return n.replace("&", " e ").replace(Regex("[^a-z0-9]+"), " ").trim()
}
