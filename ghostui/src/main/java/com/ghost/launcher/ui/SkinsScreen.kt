package com.ghost.launcher.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.auth.AccountStore
import com.ghost.launcher.auth.MsAuth
import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.core.Settings
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.skin.SkinAnim
import com.ghost.launcher.skin.SkinEntry
import com.ghost.launcher.skin.SkinKind
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.skin.SkinViewer
import com.ghost.launcher.theme.GlassCard
import kotlinx.coroutines.launch

/** Cara del jugador (con la capa exterior) recortada de la skin. */
@Composable
fun SkinHead(bmp: Bitmap, modifier: Modifier = Modifier) {
    val img = remember(bmp) { bmp.asImageBitmap() }
    Canvas(modifier) {
        val dst = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        drawImage(img, IntOffset(8, 8), IntSize(8, 8), IntOffset.Zero, dst, filterQuality = FilterQuality.None)
        if (bmp.height >= 64) {
            drawImage(img, IntOffset(40, 8), IntSize(8, 8), IntOffset.Zero, dst, filterQuality = FilterQuality.None)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkinsScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_VARIABLE") val rev = SkinStore.revision
    val current = SkinStore.current()
    val slim = SkinStore.isSlim(current)
    val account = AccountStore.active?.takeIf { !it.local }

    var anim by remember { mutableStateOf(SkinAnim.IDLE) }
    var filter by remember { mutableStateOf("all") }
    var pending by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var applying by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pending = uri
    }
    LaunchedEffect(account?.uuid) {
        if (account != null && SkinStore.accountSkin == null) SkinStore.syncAccount(account)
    }

    val list = SkinStore.all.filter {
        when (filter) {
            "fav" -> it.id in SkinStore.favorites
            "free" -> it.kind == SkinKind.BUILTIN && !it.premium
            "premium" -> it.premium
            "mine" -> it.kind != SkinKind.BUILTIN
            else -> true
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            GlassCard(Modifier.fillMaxWidth().enter(0)) {
                Text(current.name, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(
                    when (current.kind) {
                        SkinKind.BUILTIN -> if (current.premium) "Incluida · se canjea en la tienda" else "Incluida · gratis"
                        SkinKind.CUSTOM -> "Tuya · importada del dispositivo"
                        SkinKind.ACCOUNT -> "De tu cuenta de Microsoft"
                    },
                    color = cs.onSurfaceVariant, fontSize = 12.sp
                )
                SkinViewer(
                    SkinStore.bitmap(current), slim, anim,
                    Modifier.fillMaxWidth().height(320.dp), animate = Settings.fx
                )
                Text("Arrastra para girar", color = cs.onSurfaceVariant, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(anim == SkinAnim.IDLE, { anim = SkinAnim.IDLE }, { Text("Reposo") })
                    FilterChip(anim == SkinAnim.WALK, { anim = SkinAnim.WALK }, { Text("Caminar") })
                    FilterChip(!slim, { SkinStore.setSlim(current, false) }, { Text("Steve") })
                    FilterChip(slim, { SkinStore.setSlim(current, true) }, { Text("Alex") })
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { picker.launch(arrayOf("image/png")) }) { Text("Importar PNG") }
                    OutlinedButton(onClick = { SkinStore.toggleFavorite(current.id) }) {
                        Text(if (current.id in SkinStore.favorites) "♥ Favorita" else "♡ Favorita")
                    }
                    if (current.kind == SkinKind.CUSTOM) {
                        OutlinedButton(onClick = { SkinStore.delete(current) }) { Text("Eliminar") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (account != null) {
                    Button(
                        onClick = {
                            applying = true
                            message = null
                            scope.launch {
                                try {
                                    MsAuth.uploadSkin(account, SkinStore.pngBytes(current), slim)
                                    message = "Skin aplicada a tu cuenta ${account.name}. Se verá en el juego y en servidores."
                                    RecentActivity.add("Skin aplicada a la cuenta: ${current.name}")
                                } catch (e: Exception) {
                                    GLog.e("Skins", "No se pudo aplicar la skin", e)
                                    message = e.message ?: "No se pudo aplicar la skin"
                                }
                                applying = false
                            }
                        },
                        enabled = !applying,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (applying) "Subiendo…" else "Aplicar a mi cuenta Microsoft") }
                } else {
                    Text(
                        "Sin sesión, la skin solo se ve en el launcher. Con una cuenta de Microsoft puedes aplicarla a tu cuenta de Minecraft.",
                        color = cs.onSurfaceVariant, fontSize = 12.sp
                    )
                }
                if (message != null) Text(message!!, modifier = Modifier.padding(top = 6.dp), fontSize = 13.sp)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "Todas", "fav" to "Favoritas", "free" to "Gratis", "premium" to "Tienda", "mine" to "Mías").forEach { (k, l) ->
                    FilterChip(filter == k, { filter = k }, { Text(l) })
                }
            }
        }
        if (list.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text("No hay skins en este filtro.", color = cs.onSurfaceVariant) }
        }
        items(list, key = { it.id }) { e ->
            SkinCard(e, selected = e.id == current.id) {
                if (!SkinStore.select(e)) message = "${e.name} se canjea en Ghost Store con Ghost Coins (gratis de ganar)."
                else message = null
            }
        }
    }

    pending?.let { uri ->
        var name by remember { mutableStateOf("") }
        var slimSel by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Importar skin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!slimSel, { slimSel = false }, { Text("Steve (brazo ancho)") })
                        FilterChip(slimSel, { slimSel = true }, { Text("Alex (brazo fino)") })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    SkinStore.importPng(uri, name, slimSel)
                        .onSuccess { SkinStore.select(it); message = "Skin importada." }
                        .onFailure { message = it.message ?: "No se pudo importar la skin" }
                    pending = null
                }) { Text("Importar") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun SkinCard(e: SkinEntry, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val locked = e.premium && !Premium.owns("skin:${e.id}")
    Surface(
        Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = cs.surface.copy(alpha = 0.6f),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) cs.primary else cs.outline)
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SkinHead(SkinStore.bitmap(e), Modifier.size(64.dp))
            Spacer(Modifier.height(6.dp))
            Text(e.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            val tag = buildString {
                if (e.id in SkinStore.favorites) append("♥ ")
                if (e.premium) append(if (locked) "🔒 Tienda" else "✔ Tienda")
                else if (e.kind == SkinKind.BUILTIN) append("Gratis")
                else append("Mía")
            }
            Text(tag, color = cs.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}
