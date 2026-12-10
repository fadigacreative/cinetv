package com.fadiga.cinetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text
import com.fadiga.cinetv.CineApp

/**
 * Pede o PIN do conteúdo adulto. Se ainda não houver PIN, pede para criar (digitar 2x).
 */
@Composable
fun PinDialog(onDismiss: () -> Unit, onUnlocked: () -> Unit, forceCreate: Boolean = false) {
    val prefs = CineApp.instance.prefs
    val creating = forceCreate || prefs.pinHash.isBlank()
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val title = when {
        !creating -> "Conteúdo restrito — digite o PIN"
        first == null -> "Crie um PIN de 4 dígitos"
        else -> "Confirme o PIN"
    }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }

    fun digit(d: String) {
        if (pin.length >= 4) return
        pin += d
        if (pin.length == 4) {
            if (!creating) {
                if (prefs.checkPin(pin)) onUnlocked() else { msg = "PIN incorreto"; pin = "" }
            } else if (first == null) {
                first = pin; pin = ""; msg = ""
            } else {
                if (first == pin) { prefs.setPin(pin); onUnlocked() } else { msg = "Os PINs não conferem"; first = null; pin = "" }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.background(Panel, RoundedCornerShape(16.dp)).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier.size(22.dp).background(
                            if (i < pin.length) Accent else Color.White.copy(alpha = 0.15f), RoundedCornerShape(50),
                        ),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(msg, color = Color(0xFFFF6B6B), fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✕"))
            rows.forEachIndexed { ri, r ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(4.dp)) {
                    r.forEachIndexed { ci, k ->
                        TvButton(
                            k,
                            onClick = {
                                when (k) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "✕" -> onDismiss()
                                    else -> digit(k)
                                }
                            },
                            modifier = Modifier.width(72.dp).then(if (ri == 0 && ci == 0) Modifier.focusRequester(fr) else Modifier),
                        )
                    }
                }
            }
        }
    }
}
