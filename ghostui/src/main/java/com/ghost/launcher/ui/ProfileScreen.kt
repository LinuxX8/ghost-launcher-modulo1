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
import androidx.compose.runtime.setValue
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
    return if (a != null) Player(a.name, a.dashedUuid, !a.local)
    else Player("Invitado", AccountStore.offlineUuid("Invitado"), false)
}

@Composable
fun ProfileScreen(onGo: (Section) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val player = currentPlayer()
    var showLocal by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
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
                    Premium.titleText?.let { Text(it, color = cs.onSurfaceVariant, fontSize = 13.sp) }
                    Text(
                        if (player.microsoft) "Cuenta Microsoft" else if (AccountStore.active?.local == true) "Perfil local · sin sesión" else "Invitado · sin sesión",
                        color = cs.onSurfaceVariant, fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("UUID", color = cs.onSurfaceVariant, fontSize = 12.sp)
            Text(player.uuid, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            if (!player.microsoft) {
                Text(
                    "Este UUID es el de modo sin conexión: no pertenece a una cuenta de Minecraft.",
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
                        Text(
                            (if (a.local) "Perfil local" else "Microsoft") + " · " + (if (isActive) "activo" else "guardado"),
                            color = cs.onSurfaceVariant, fontSize = 12.sp
                        )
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
                    }) { Text(if (a.local) "Quitar" else "Cerrar sesión") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { AccountStore.adding = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (AccountStore.accounts.isEmpty()) "Iniciar sesión con Microsoft" else "Añadir cuenta Microsoft")
            }
            OutlinedButton(onClick = { showLocal = true }, modifier = Modifier.fillMaxWidth()) { Text("Crear perfil local (sin Microsoft)") }
        }

        GlassCard(Modifier.fillMaxWidth().enter(3)) {
            Text("🪙 ${com.ghost.launcher.store.Wallet.coins} Ghost Coins", fontWeight = FontWeight.Bold)
            Text(
                "Todo Ghost es gratis. Las monedas se ganan con misiones y la recompensa diaria y se canjean por cosméticos del launcher.",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onGo(Section.STORE) }) { Text("Abrir Ghost Store") }
        }
    }
    if (showLocal) LocalProfileDialog { showLocal = false }
}

/** Explicación y creación de un perfil local. */
@Composable
fun LocalProfileDialog(onDismiss: () -> Unit) {
    var name by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var error by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Perfil local") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Un perfil local NO es una cuenta de Microsoft: no hay sesión ni token. Sirve para modo un jugador y para servidores que admiten modo sin conexión. No puede entrar a servidores con autenticación oficial, no tiene skin sincronizada y no verifica que tengas Minecraft. El juego es un producto de pago de Mojang.",
                    fontSize = 13.sp
                )
                Text("Elige un nombre propio; no uses el nombre de otra persona.", fontSize = 12.sp)
                androidx.compose.material3.OutlinedTextField(
                    name, { name = it; error = null }, label = { Text("Nombre (3 a 16)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), isError = error != null,
                    supportingText = { if (error != null) Text(error!!) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val e = AccountStore.addLocal(name)
                if (e == null) {
                    AccountStore.localAck = true
                    RecentActivity.add("Perfil local creado: ${name.trim()}")
                    onDismiss()
                } else error = e
            }) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
