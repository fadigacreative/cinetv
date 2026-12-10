package com.fadiga.cinetv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fadiga.cinetv.data.Prefs
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread

/**
 * Servidor HTTP mínimo na rede local: o celular abre a página e envia login e chaves,
 * evitando digitar com o controle remoto.
 */
class PhoneSetupServer(private val prefs: Prefs, private val onSaved: () -> Unit) {
    private var server: ServerSocket? = null
    var port = 0
        private set
    /** token aleatório no endereço do QR: outros aparelhos da rede não conseguem alterar a configuração */
    private val token = java.util.UUID.randomUUID().toString().replace("-", "").take(10)

    fun start(): String? {
        val ip = localIp() ?: return null
        val s = ServerSocket(0)
        server = s
        port = s.localPort
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val c = try { s.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) { runCatching { handle(c) }; runCatching { c.close() } }
            }
        }
        return "http://$ip:$port/$token"
    }

    fun stop() { runCatching { server?.close() } }

    private fun handle(c: Socket) {
        c.soTimeout = 15000
        val input = c.getInputStream().bufferedReader(Charsets.UTF_8)
        val requestLine = input.readLine() ?: return
        var contentLength = 0
        while (true) {
            val l = input.readLine() ?: break
            if (l.isEmpty()) break
            if (l.startsWith("Content-Length:", true)) contentLength = l.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        val path = requestLine.split(' ').getOrNull(1).orEmpty()
        if (path.trimStart('/').substringBefore('?') != token) {
            val body = "Acesso negado. Leia o QR code mostrado na TV.".toByteArray(Charsets.UTF_8)
            val out = c.getOutputStream()
            out.write("HTTP/1.1 403 Forbidden\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
            out.write(body); out.flush()
            return
        }
        var saved = false
        if (requestLine.startsWith("POST")) {
            val buf = CharArray(contentLength.coerceIn(0, 16_384))
            var read = 0
            while (read < buf.size) {
                val n = input.read(buf, read, buf.size - read)
                if (n < 0) break
                read += n
            }
            val form = String(buf, 0, read).split('&').mapNotNull {
                val k = it.substringBefore('=')
                val v = URLDecoder.decode(it.substringAfter('=', ""), "UTF-8").trim()
                if (k.isBlank()) null else k to v
            }.toMap()
            form["server1"]?.takeIf { it.isNotBlank() }?.let { prefs.server1 = it }
            form["server2"]?.let { prefs.server2 = it }
            form["user"]?.takeIf { it.isNotBlank() }?.let { prefs.user = it }
            form["pass"]?.takeIf { it.isNotBlank() }?.let { prefs.pass = it }
            form["tmdb"]?.takeIf { it.isNotBlank() }?.let { prefs.tmdbKeyCustom = it }
            form["omdb"]?.takeIf { it.isNotBlank() }?.let { prefs.omdbKeyCustom = it }
            form["gemini"]?.takeIf { it.isNotBlank() }?.let { prefs.geminiKeyCustom = it }
            saved = true
            onSaved()
        }
        val html = page(saved)
        val bytes = html.toByteArray(Charsets.UTF_8)
        val out = c.getOutputStream()
        out.write(
            ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n")
                .toByteArray(),
        )
        out.write(bytes)
        out.flush()
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")

    private fun mask(s: String) = if (s.isBlank()) "não configurada" else "configurada (…${s.takeLast(4)})"

    private fun page(saved: Boolean) = """
        <!doctype html><html lang="pt-br"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <title>CineTV – configurar</title>
        <style>
        body{font-family:system-ui,sans-serif;background:#0b0d12;color:#fff;margin:0;padding:20px;max-width:520px}
        h1{font-size:22px} label{display:block;margin:14px 0 4px;color:#9aa3b5;font-size:14px}
        input{width:100%;box-sizing:border-box;padding:12px;border-radius:10px;border:1px solid #3a4255;background:#151923;color:#fff;font-size:16px}
        button{margin-top:20px;width:100%;padding:14px;border:0;border-radius:10px;background:#7c5cff;color:#fff;font-size:17px;font-weight:600}
        .ok{background:#1e7a46;padding:12px;border-radius:10px} small{color:#9aa3b5}
        </style></head><body>
        <h1>CineTV · configuração</h1>
        ${if (saved) "<p class=ok>Salvo! Pode voltar para a TV.</p>" else ""}
        <form method="post">
        <label>Servidor (URL)</label><input name="server1" value="${esc(prefs.server1)}">
        <label>Servidor reserva (URL 2)</label><input name="server2" value="${esc(prefs.server2)}">
        <label>Usuário</label><input name="user" value="${esc(prefs.user)}" autocomplete="off">
        <label>Senha <small>(${if (prefs.pass.isBlank()) "não definida" else "definida — deixe vazio para manter"})</small></label><input name="pass" type="password" autocomplete="off">
        <label>Chave TMDB <small>${mask(prefs.tmdbKey)}</small></label><input name="tmdb" autocomplete="off">
        <label>Chave OMDb <small>${mask(prefs.omdbKey)}</small></label><input name="omdb" autocomplete="off">
        <label>Chave Gemini <small>${mask(prefs.geminiKey)}</small></label><input name="gemini" autocomplete="off">
        <button type="submit">Salvar na TV</button>
        </form>
        <p><small>Campos de chave vazios mantêm o valor atual.</small></p>
        </body></html>
    """.trimIndent()

    companion object {
        fun localIp(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}

@Composable
fun QrCode(text: String, size: Dp = 220.dp) {
    val matrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0) }
    Box(Modifier.background(Color.White).padding(12.dp)) {
        Canvas(Modifier.size(size)) {
            val n = matrix.width
            val cell = this.size.width / n
            for (y in 0 until n) for (x in 0 until n) {
                if (matrix.get(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
