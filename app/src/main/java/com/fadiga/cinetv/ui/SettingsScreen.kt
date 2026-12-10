package com.fadiga.cinetv.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.fadiga.cinetv.BuildConfig
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Region
import com.fadiga.cinetv.data.TmdbApi
import com.fadiga.cinetv.data.Updater
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(firstRun: Boolean, onDone: () -> Unit) {
    val app = CineApp.instance
    val prefs = app.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }

    var server1 by remember { mutableStateOf(prefs.server1) }
    var server2 by remember { mutableStateOf(prefs.server2) }
    var user by remember { mutableStateOf(prefs.user) }
    var pass by remember { mutableStateOf(prefs.pass) }
    var status by remember { mutableStateOf("") }
    var askNewPin by remember { mutableStateOf(false) }
    var askOldPin by remember { mutableStateOf(false) }

    // servidor para configurar pelo celular
    var phoneUrl by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        val srv = PhoneSetupServer(prefs) {
            scope.launch {
                server1 = prefs.server1; server2 = prefs.server2; user = prefs.user; pass = prefs.pass
                refresh++
                status = "Recebido do celular."
            }
        }
        phoneUrl = runCatching { srv.start() }.getOrNull()
        onDispose { srv.stop() }
    }

    fun save() {
        prefs.server1 = server1.trim(); prefs.server2 = server2.trim()
        prefs.user = user.trim(); prefs.pass = pass.trim()
        prefs.activeServer = ""
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 28.dp)) {
        item {
            if (firstRun) {
                Text("Bem-vindo ao CineTV", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Entre com os dados da sua lista (Xtream Codes).", color = Muted)
                Spacer(Modifier.height(16.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                Column(Modifier.weight(1f).widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Section("Conta da lista")
                    Field("Servidor (URL)", server1) { server1 = it }
                    Field("Servidor reserva (URL 2)", server2) { server2 = it }
                    Field("Usuário", user) { user = it }
                    Field("Senha", pass, password = true) { pass = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton(if (firstRun) "Entrar" else "Salvar e recarregar", onClick = {
                            save()
                            status = "Testando login…"
                            scope.launch {
                                val err = app.repo.testLogin()
                                if (err == null) { status = "Conectado."; onDone() } else status = err
                            }
                        })
                    }
                    if (status.isNotBlank()) Text(status, color = if (status.startsWith("Conectado") || status.startsWith("Recebido") || status.endsWith("ok.")) Color(0xFF2ECC71) else Gold, fontSize = 14.sp)
                }
                Column(Modifier.widthIn(min = 260.dp, max = 340.dp)) {
                    Section("Configurar pelo celular")
                    val url = phoneUrl
                    if (url != null) {
                        Text("Aponte a câmera do celular (mesmo Wi-Fi) e cole login e chaves por lá.", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        QrCode(url)
                        Spacer(Modifier.height(6.dp))
                        Text(url, color = Color.White, fontSize = 14.sp)
                    } else {
                        Text("Conecte a TV ao Wi-Fi para usar esta opção.", color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }

        if (!firstRun) item {
            key(refresh) {
                Column(Modifier.padding(top = 24.dp).widthIn(max = 1100.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val load = remember { CineApp.instance.filesDir.resolve("load_times.txt").takeIf { it.exists() }?.readText() }
                    if (!load.isNullOrBlank()) Text("Último carregamento: $load", color = Muted, fontSize = 13.sp)
                    val crash = remember { CineApp.instance.filesDir.resolve("last_crash.txt").takeIf { it.exists() }?.readText() }
                    if (crash != null) {
                        Section("Último erro do app")
                        Text(crash.lines().take(4).joinToString("\n"), color = Muted, fontSize = 13.sp, maxLines = 4)
                    }
                    Section("Serviços de informações")
                    Text(
                        "TMDB (capas, gêneros, temas): ${if (prefs.tmdbKey.isNotBlank()) "ativo" else "sem chave"}\n" +
                            "OMDb (Rotten/Metacritic): ${if (prefs.omdbKey.isNotBlank()) "ativo" else "sem chave"}\n" +
                            "IA Gemini: ${if (prefs.geminiKey.isNotBlank()) "ativa" else "sem chave"}",
                        color = Color(0xFFD5DAE5), fontSize = 16.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton("Testar TMDB", small = true, onClick = {
                            scope.launch {
                                status = try {
                                    withContext(Dispatchers.IO) { TmdbApi(prefs.tmdbKey).test() }; "TMDB ok."
                                } catch (e: Exception) { "TMDB: ${e.message}" }
                            }
                        })
                        TvButton("Reorganizar catálogo (limpa cache do TMDB)", small = true, onClick = { app.repo.clearTmdbCache() })
                        TvButton("Atualizar lista agora", small = true, onClick = { app.repo.start(force = true); Toast.makeText(ctx, "Atualizando…", Toast.LENGTH_SHORT).show() })
                    }

                    Section("TV ao vivo")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val states = listOf("") + Region.states.keys
                        TvButton("Minha região: ${Region.states[prefs.region] ?: "todas"}", small = true, onClick = {
                            prefs.region = states[(states.indexOf(prefs.region) + 1) % states.size]; refresh++
                        })
                        TvButton("Formato: ${if (prefs.liveFormat == "ts") "MPEG-TS" else "HLS (m3u8)"}", small = true, onClick = {
                            prefs.liveFormat = if (prefs.liveFormat == "ts") "m3u8" else "ts"; refresh++
                        })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton("Prévia do canal no guia: ${if (prefs.livePreview) "ligada" else "desligada"}", small = true, selected = prefs.livePreview, onClick = {
                            prefs.livePreview = !prefs.livePreview; refresh++
                        })
                    }
                    Text("Se os canais travarem, experimente trocar o formato para HLS. A prévia usa mais internet; em aparelhos simples, deixe desligada.", color = Muted, fontSize = 14.sp)

                    Section("Reprodução")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvButton("Qualidade preferida: ${prefs.preferredQuality}", small = true, onClick = {
                            val qs = listOf("FHD", "4K", "HD")
                            prefs.preferredQuality = qs[(qs.indexOf(prefs.preferredQuality) + 1) % qs.size]; refresh++
                        })
                        TvButton("Áudio preferido: ${if (prefs.preferredAudio == "DUB") "dublado" else "legendado"}", small = true, onClick = {
                            prefs.preferredAudio = if (prefs.preferredAudio == "DUB") "LEG" else "DUB"; refresh++
                        })
                        TvButton("Player: ${if (prefs.externalPlayer) "externo (VLC/Just Player…)" else "interno"}", small = true, onClick = {
                            prefs.externalPlayer = !prefs.externalPlayer; refresh++
                        })
                    }
                    Text("4K costuma travar mais quando o servidor ou o Wi-Fi está lento: FHD é o padrão mais estável.", color = Muted, fontSize = 14.sp)

                    Section("Início")
                    TvButton("Esconder no Início títulos com nota abaixo de ${fmtRating(prefs.homeMinRating.toDouble())}", small = true, onClick = {
                        val opts = listOf(0f, 5f, 5.5f, 6f, 6.5f, 7f)
                        prefs.homeMinRating = opts[(opts.indexOf(prefs.homeMinRating).coerceAtLeast(0) + 1) % opts.size]; refresh++
                    })

                    Section("Conteúdo adulto")
                    TvButton(if (prefs.pinHash.isBlank()) "Criar PIN" else "Trocar PIN", small = true, onClick = {
                        if (prefs.pinHash.isBlank()) askNewPin = true else askOldPin = true
                    })
                    Text("Canais, filmes e séries adultos ficam escondidos e só aparecem na seção Adultos, com PIN. O bloqueio volta ao sair do app.", color = Muted, fontSize = 14.sp)

                    Section("Atualização")
                    val upd by Updater.status.collectAsStateWithLifecycle()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val a = upd
                        if (a is Updater.Status.Available) {
                            TvButton("Instalar versão ${a.version}", small = true, selected = true, onClick = {
                                scope.launch { Updater.downloadAndInstall(ctx, a.url) }
                            })
                        } else {
                            TvButton("Verificar atualização", small = true, onClick = { scope.launch { Updater.check() } })
                        }
                        Text(
                            when (a) {
                                Updater.Status.Checking -> "Verificando…"
                                Updater.Status.UpToDate -> "Você está na versão mais recente."
                                is Updater.Status.Downloading -> "Baixando… ${a.percent}%"
                                is Updater.Status.Error -> a.message
                                is Updater.Status.Available -> "Nova versão disponível"
                                else -> ""
                            },
                            color = Muted, fontSize = 13.sp,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Text("CineTV ${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 14.sp)
                }
            }
        }
    }

    if (askOldPin) PinDialog(onDismiss = { askOldPin = false }, onUnlocked = { askOldPin = false; askNewPin = true })
    if (askNewPin) PinDialog(onDismiss = { askNewPin = false }, onUnlocked = { askNewPin = false; refresh++ }, forceCreate = true)
}

@Composable
private fun key(k: Any, content: @Composable () -> Unit) = androidx.compose.runtime.key(k) { content() }

@Composable
private fun Section(text: String) {
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(top = 14.dp))
}

@Composable
private fun Field(label: String, value: String, password: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { androidx.compose.material3.Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Uri),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF3A4255),
            focusedLabelColor = Accent, unfocusedLabelColor = Muted, cursorColor = Accent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
