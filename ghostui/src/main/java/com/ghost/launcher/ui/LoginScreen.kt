package com.ghost.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.auth.AccountStore
import com.ghost.launcher.auth.MsAuth
import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.core.Settings
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.theme.GlassCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Inicio de sesión: logo que flota, tarjeta de cristal y código de dispositivo de Microsoft. */
@Composable
fun LoginScreen() {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf<MsAuth.DeviceCode?>(null) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var clientId by remember { mutableStateOf(Settings.msClientId) }
    var job by remember { mutableStateOf<Job?>(null) }

    val tr = rememberInfiniteTransition(label = "login")
    val floatY by tr.animateFloat(
        -10f, 10f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float"
    )
    val glow by tr.animateFloat(
        0.5f, 1f, infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow"
    )
    val fx = Settings.fx

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.height(24.dp))
        GhostLogo(
            Modifier.size(112.dp).graphicsLayer { translationY = if (fx) floatY else 0f }.alpha(if (fx) glow else 1f),
            cs.primary, cs.background
        )
        Spacer(Modifier.height(10.dp))
        Text("GHOST LAUNCHER", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 6.sp, modifier = Modifier.enter(0))
        Text("Minecraft Java en tu Android", color = cs.onSurfaceVariant, modifier = Modifier.enter(1))
        Spacer(Modifier.height(20.dp))

        GlassCard(Modifier.widthIn(max = 460.dp).fillMaxWidth().enter(2)) {
            val dc = code
            if (dc == null) {
                Text("Iniciar sesión", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Inicio de sesión oficial de Microsoft. Verás un código para aprobar desde microsoft.com/link; Ghost nunca ve tu contraseña.",
                    color = cs.onSurfaceVariant, fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = clientId, onValueChange = { clientId = it },
                    label = { Text("Client ID de Azure") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Se registra gratis en Azure; mira el README, sección Cuentas.") }
                )
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(error!!, color = cs.error, fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        error = null
                        working = true
                        job = scope.launch {
                            try {
                                Settings.updateMsClientId(clientId)
                                val c = MsAuth.startDeviceCode()
                                code = c
                                val tokens = MsAuth.pollForToken(c)
                                val acc = MsAuth.completeLogin(tokens)
                                AccountStore.upsert(acc)
                                SkinStore.syncAccount(acc)
                                RecentActivity.add("Sesión iniciada: ${acc.name}")
                                com.ghost.launcher.store.Missions.emit("ms_login")
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                GLog.e("Auth", "Login fallido", e)
                                error = e.message ?: "No se pudo iniciar sesión"
                                code = null
                            } finally {
                                working = false
                            }
                        }
                    },
                    enabled = !working && clientId.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (working) "Conectando…" else "Iniciar sesión con Microsoft") }
            } else {
                Text("Escribe este código", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    dc.userCode, fontFamily = FontFamily.Monospace, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 4.sp, color = cs.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text("en ${dc.verificationUri} e inicia sesión con tu cuenta de Microsoft.", color = cs.onSurfaceVariant, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("código", dc.userCode))
                    }) { Text("Copiar código") }
                    Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dc.verificationUri))) }) {
                        Text("Abrir página")
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Esperando tu aprobación…", color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                TextButton(onClick = {
                    job?.cancel()
                    code = null
                    working = false
                }) { Text("Cancelar") }
            }
        }

        Spacer(Modifier.height(14.dp))
        var showLocal by remember { mutableStateOf(false) }
        OutlinedButton(
            onClick = { showLocal = true },
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().enter(3)
        ) { Text("Crear perfil local (sin Microsoft)") }
        if (showLocal) LocalProfileDialog { showLocal = false }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                AccountStore.guest = true
                AccountStore.adding = false
            },
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().enter(3)
        ) { Text("Explorar sin iniciar sesión") }
        Text(
            "Sin sesión puedes usar skins, mods, versiones y ajustes. Para jugar necesitas una cuenta de Microsoft con Minecraft Java.",
            color = cs.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp).padding(top = 8.dp)
        )
        if (AccountStore.adding || AccountStore.accounts.isNotEmpty()) {
            TextButton(onClick = { AccountStore.adding = false; job?.cancel() }) { Text("Volver") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
