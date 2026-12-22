package com.ghost.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.auth.AccountStore
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.core.Settings
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.skin.SkinAnim
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.skin.SkinViewer
import com.ghost.launcher.theme.GlassCard
import kotlinx.coroutines.launch

/** Identidad del jugador que se muestra en el launcher (nombre y UUID). */
data class Player(val name: String, val uuid: String, val microsoft: Boolean)

fun currentPlayer(): Player {
    val a = AccountStore.active
    return if (a != null) Player(a.name, a.dashedUuid, true)
    else Player("Invitado", AccountStore.offlineUuid("Invitado"), false)
}

@Composable
fun ProfileScreen(onGo: (Section) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val player = currentPlayer()
    val entry = SkinStore.current()
    val bmp = SkinStore.bitmap(entry)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard(Modifier.fillMaxWidth().enter(0)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarFrame(Premium.effectiveFrame, 96.dp) { SkinHead(bmp, Modifier.fillMaxSize()) }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(player.name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Premium.badgeText?.let { Text(it, color = cs.primary, fontWeight = FontWeight.Bold) }
                    Text(
                        if (player.microsoft) "Cuenta Microsoft" else "Invitado · sin sesión",
                        color = cs.onSurfaceVariant, fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("UUID", color = cs.onSurfaceVariant, fontSize = 12.sp)
            Text(player.uuid, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            if (!player.microsoft) {
                Text(
                    "Este UUID es el de modo sin conexión: no es de una cuenta de Minecraft.",
                    color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        GlassCard(Modifier.fillMaxWidth().enter(1)) {
            Text("Skin actual: ${entry.name}", fontWeight = FontWeight.Bold)
            SkinViewer(
                bmp, SkinStore.isSlim(entry), SkinAnim.IDLE,
                Modifier.fillMaxWidth().height(240.dp), animate = Settings.fx
            )
            OutlinedButton(onClick = { onGo(Section.SKINS) }, modifier = Modifier.fillMaxWidth()) { Text("Cambiar skin") }
        }

        GlassCard(Modifier.fillMaxWidth().enter(2)) {
            Text("Cuentas", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (AccountStore.accounts.isEmpty()) {
                Text("No hay ninguna cuenta guardada.", color = cs.onSurfaceVariant)
            }
            AccountStore.accounts.forEach { a ->
                val isActive = a.uuid == AccountStore.activeUuid
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, fontWeight = FontWeight.Bold)
                        Text(if (isActive) "Activa" else "Guardada", color = cs.onSurfaceVariant, fontSize = 12.sp)
                    }
                    if (!isActive) {
                        TextButton(onClick = {
                            AccountStore.setActive(a.uuid)
                            AccountStore.guest = false
                            scope.launch { SkinStore.syncAccount(a) }
                        }) { Text("Cambiar") }
                    }
                    TextButton(onClick = {
                        AccountStore.remove(a.uuid)
                        scope.launch { SkinStore.syncAccount(AccountStore.active) }
                        RecentActivity.add("Sesión cerrada: ${a.name}")
                    }) { Text("Cerrar sesión") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { AccountStore.adding = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (AccountStore.accounts.isEmpty()) "Iniciar sesión con Microsoft" else "Añadir otra cuenta")
            }
        }

        GlassCard(Modifier.fillMaxWidth().enter(3)) {
            Text(if (Premium.active) "💎 Ghost Premium activo" else "Ghost Free", fontWeight = FontWeight.Bold)
            Text(
                "Premium solo añade apariencia: temas, marcos, insignias y efectos. Todo lo esencial es gratis.",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onGo(Section.PREMIUM) }) { Text("Ver Ghost Premium") }
        }
    }
}

