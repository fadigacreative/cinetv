package com.fadiga.cinetv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.fadiga.cinetv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/** Atualização automática a partir das releases do GitHub. */
object Updater {
    private const val LATEST = "https://api.github.com/repos/fadigacreative/cinetv/releases/latest"

    sealed class Status {
        data object Idle : Status()
        data object Checking : Status()
        data object UpToDate : Status()
        data class Available(val version: String, val url: String) : Status()
        data class Downloading(val percent: Int) : Status()
        data class Error(val message: String) : Status()
    }

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()

    /** o usuário escolheu "Depois" nesta sessão */
    var dismissed = false

    suspend fun check() = withContext(Dispatchers.IO) {
        if (_status.value is Status.Downloading) return@withContext
        _status.value = Status.Checking
        _status.value = try {
            val o = AppJson.parseToJsonElement(
                Http.get(LATEST, mapOf("Accept" to "application/vnd.github+json")),
            ).obj() ?: throw IllegalStateException("Resposta inválida")
            val tag = o.s("tag_name") ?: throw IllegalStateException("Sem versão publicada")
            val code = tag.substringAfterLast('.').toIntOrNull() ?: 0
            val url = o["assets"].arr()?.mapNotNull { it.obj() }
                ?.firstOrNull { (it.s("name") ?: "").endsWith(".apk") }?.s("browser_download_url")
            if (code > BuildConfig.VERSION_CODE && url != null && trusted(url)) Status.Available(tag.removePrefix("v"), url)
            else Status.UpToDate
        } catch (e: Exception) {
            Status.Error("Não foi possível verificar: ${e.message}")
        }
    }

    /** Só baixa APK publicado nas releases deste repositório, por HTTPS. */
    private fun trusted(url: String): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return u.scheme == "https" && u.host == "github.com" &&
            (u.path ?: "").startsWith("/fadigacreative/cinetv/releases/download/")
    }

    /** Baixa o APK e abre o instalador do Android. */
    suspend fun downloadAndInstall(ctx: Context, url: String) {
        if (!trusted(url)) { _status.value = Status.Error("Endereço de atualização não confiável."); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
            // primeira vez: o Android pede para liberar "instalar apps desconhecidos" para o CineTV
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            _status.value = Status.Error("Libere \"Instalar apps desconhecidos\" para o CineTV e toque em Atualizar de novo.")
            return
        }
        val file = withContext(Dispatchers.IO) {
            try {
                _status.value = Status.Downloading(0)
                val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                val out = File(dir, "cinetv.apk")
                Http.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
                    val body = r.body ?: throw IllegalStateException("Download vazio")
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        out.outputStream().use { o ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L
                            var lastPct = -1
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                o.write(buf, 0, n)
                                done += n
                                if (total > 0) {
                                    val pct = (done * 100 / total).toInt()
                                    if (pct != lastPct) { lastPct = pct; _status.value = Status.Downloading(pct) }
                                }
                            }
                        }
                    }
                }
                out
            } catch (e: Exception) {
                _status.value = Status.Error("Falha no download: ${e.message}")
                null
            }
        } ?: return
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        _status.value = Status.Idle
    }
}
