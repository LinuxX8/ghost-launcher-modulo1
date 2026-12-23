package com.ghost.launcher.ui

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.core.Settings
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.premium.StoreItem
import com.ghost.launcher.skin.SkinAnim
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.skin.SkinViewer
import com.ghost.launcher.store.Missions
import com.ghost.launcher.store.Period
import com.ghost.launcher.store.Wallet
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.theme.Palettes
import com.ghost.launcher.theme.ThemeStore

private val kindLabels = listOf(
    "frame" to "Marcos", "badge" to "Insignias", "bg" to "Fondos", "theme" to "Temas", "skin" to "Skins", "title" to "Títulos"
)

/**
 * Ghost Store: cosméticos de Ghost UI que se canjean con Ghost Coins, una moneda que se gana gratis
 * con misiones y la recompensa diaria. No hay pagos ni anuncios.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen() {
    val cs = MaterialTheme.colorScheme
    var tab by remember { mutableIntStateOf(0) }
    var cat by remember { mutableStateOf("all") }
    var confirm by remember { mutableStateOf<StoreItem?>(null) }
    var preview by remember { mutableStateOf<StoreItem?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    @Suppress("UNUSED_VARIABLE") val rev = Missions.revision

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(Modifier.fillMaxWidth().enter(0)) {
                Text("🪙 ${Wallet.coins} Ghost Coins", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Gratis: se ganan con misiones y la recompensa diaria. Los cosméticos son solo de Ghost Launcher y no se ven dentro de servidores.",
                    color = cs.onSurfaceVariant, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        val r = Missions.claimDaily()
                        msg = if (r > 0) "+$r Ghost Coins. Racha: ${Missions.streak} día(s)." else "Ya reclamaste la recompensa de hoy."
                    }, enabled = Missions.canClaimDaily()) { Text(if (Missions.canClaimDaily()) "Recompensa diaria" else "Reclamada hoy") }
                    Text("Racha: ${Missions.streak}", color = cs.onSurfaceVariant)
                }
                Text(
                    "Las monedas se guardan cifradas solo en este dispositivo; sin servidor no se pueden validar.",
                    color = cs.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                )
                if (msg != null) Text(msg!!, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Tienda", "Inventario", "Misiones", "Historial").forEachIndexed { i, l ->
                    FilterChip(tab == i, { tab = i }, { Text(l) })
                }
            }
        }
        when (tab) {
            0 -> {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(cat == "all", { cat = "all" }, { Text("Todo") })
                        FilterChip(cat == "fav", { cat = "fav" }, { Text("♥ Favoritos") })
                        kindLabels.forEach { (k, l) -> FilterChip(cat == k, { cat = k }, { Text(l) }) }
                    }
                }
                val list = Premium.catalog.filter { cat == "all" || (cat == "fav" && it.key in Premium.favorites) || it.kind == cat }
                if (list.isEmpty()) item { Text("No hay nada aquí.", color = cs.onSurfaceVariant) }
                items(list, key = { it.key }) { it ->
                    ItemRow(it, onPreview = { preview = it }, onBuy = { confirm = it })
                }
            }
            1 -> {
                val mine = Premium.catalog.filter { Premium.isOwned(it) }
                if (mine.isEmpty()) item { Text("Aún no has canjeado nada. Gana monedas con misiones y la recompensa diaria.", color = cs.onSurfaceVariant) }
                items(mine, key = { "inv" + it.key }) { it -> InventoryRow(it) }
            }
            2 -> {
                Period.values().forEach { per ->
                    item { Text(per.label, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                    items(Missions.all.filter { it.period == per }, key = { it.id }) { m ->
                        GlassCard(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.title, fontWeight = FontWeight.Bold)
                                    Text(m.desc, color = cs.onSurfaceVariant, fontSize = 12.sp)
                                }
                                Text("+${m.reward} 🪙", fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { Missions.progressOf(m).toFloat() / m.target }, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${Missions.progressOf(m)}/${m.target}", color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                if (Missions.isClaimed(m)) Text("✔ Reclamada", fontSize = 12.sp)
                                else Button(onClick = {
                                    if (Missions.claim(m)) msg = "+${m.reward} Ghost Coins por ${m.title}."
                                }, enabled = Missions.canClaim(m)) { Text("Reclamar") }
                            }
                        }
                    }
                }
            }
            else -> {
                if (Wallet.history.isEmpty()) item { Text("Sin movimientos todavía.", color = cs.onSurfaceVariant) }
                items(Wallet.history) { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(t.text, fontSize = 14.sp)
                            Text(
                                DateUtils.getRelativeTimeSpanString(t.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                                color = cs.onSurfaceVariant, fontSize = 11.sp
                            )
                        }
                        Text(
                            (if (t.delta > 0) "+" else "") + t.delta,
                            color = if (t.delta > 0) Color(0xFF34D399) else cs.error, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    confirm?.let { item ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Canjear") },
            text = {
                Text("¿Canjear ${item.cosmetic.name} por ${item.price} Ghost Coins? Te quedarían ${Wallet.coins - item.price}.")
            },
            confirmButton = {
                TextButton(onClick = {
                    msg = Premium.buy(item) ?: "Canjeado: ${item.cosmetic.name}. Equípalo en Inventario."
                    confirm = null
                    preview = null
                }) { Text("Canjear") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } }
        )
    }
    preview?.let { item ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(item.cosmetic.name) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    PreviewBody(item)
                    Spacer(Modifier.height(8.dp))
                    Text("${item.rarity} · ${item.price} 🪙", fontWeight = FontWeight.Bold)
                    Text(item.desc, fontSize = 13.sp)
                }
            },
            confirmButton = {
                if (!Premium.isOwned(item)) TextButton(onClick = { confirm = item }) { Text("Canjear") }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Cerrar") } }
        )
    }
}

@Composable
private fun PreviewBody(item: StoreItem) {
    val cs = MaterialTheme.colorScheme
    val player = currentPlayer()
    when (item.kind) {
        "frame" -> AvatarFrame(item.cosmetic.id, 120.dp) { SkinHead(SkinStore.bitmap(SkinStore.current()), Modifier.fillMaxSize()) }
        "theme" -> {
            val p = Palettes.premiumThemes.firstOrNull { it.id == item.cosmetic.id }
            if (p != null) {
                Surface(color = p.bg, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, p.primary)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(player.name, color = p.text, fontWeight = FontWeight.Bold)
                        Surface(color = p.primary, shape = RoundedCornerShape(10.dp)) {
                            Text("JUGAR", color = p.bg, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp), fontWeight = FontWeight.Bold)
                        }
                        Text("Texto secundario", color = p.muted, fontSize = 12.sp)
                    }
                }
            }
        }
        "skin" -> {
            val e = SkinStore.entry(item.cosmetic.id)
            if (e != null) SkinViewer(SkinStore.bitmap(e), SkinStore.isSlim(e), SkinAnim.IDLE, Modifier.fillMaxWidth().height(240.dp), animate = Settings.fx)
        }
        "badge" -> Text("${player.name}  ${item.cosmetic.name}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        "title" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(player.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(item.cosmetic.name, color = cs.onSurfaceVariant)
        }
        else -> Text("✨ Se aplica al fondo del launcher cuando lo equipas.")
    }
}

@Composable
private fun ItemRow(item: StoreItem, onPreview: () -> Unit, onBuy: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val owned = Premium.isOwned(item)
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) { Thumb(item) }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(item.cosmetic.name, fontWeight = FontWeight.Bold)
                Text("${item.rarity} · ${item.price} 🪙", color = cs.primary, fontSize = 12.sp)
                Text(item.desc, color = cs.onSurfaceVariant, fontSize = 12.sp)
            }
            TextButton(onClick = { Premium.toggleFavorite(item) }) { Text(if (item.key in Premium.favorites) "♥" else "♡") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPreview) { Text("Vista previa") }
            if (owned) Text("✔ En inventario", Modifier.padding(top = 10.dp), fontSize = 13.sp)
            else Button(onClick = onBuy, enabled = Wallet.coins >= item.price) { Text("Canjear") }
        }
    }
}

@Composable
private fun Thumb(item: StoreItem) {
    when (item.kind) {
        "frame" -> AvatarFrame(item.cosmetic.id, 56.dp) { SkinHead(SkinStore.bitmap(SkinStore.current()), Modifier.fillMaxSize()) }
        "skin" -> SkinStore.entry(item.cosmetic.id)?.let { SkinHead(SkinStore.bitmap(it), Modifier.size(48.dp)) }
        "theme" -> {
            val p = Palettes.premiumThemes.firstOrNull { it.id == item.cosmetic.id }
            if (p != null) Surface(Modifier.size(48.dp), shape = CircleShape, color = p.primary, border = BorderStroke(3.dp, p.bg)) {}
        }
        "badge" -> Text(item.cosmetic.name.take(2), fontSize = 26.sp)
        "title" -> Text("🏷", fontSize = 26.sp)
        else -> Text("✨", fontSize = 26.sp)
    }
}

@Composable
private fun InventoryRow(item: StoreItem) {
    val cs = MaterialTheme.colorScheme
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { Thumb(item) }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(item.cosmetic.name, fontWeight = FontWeight.Bold)
                Text(item.rarity, color = cs.onSurfaceVariant, fontSize = 12.sp)
            }
            when (item.kind) {
                "theme" -> {
                    val on = ThemeStore.themeId == item.cosmetic.id
                    if (on) Text("En uso", color = cs.primary) else Button(onClick = { ThemeStore.setTheme(item.cosmetic.id) }) { Text("Aplicar") }
                }
                "skin" -> {
                    val e = SkinStore.entry(item.cosmetic.id)
                    val on = SkinStore.currentId == item.cosmetic.id
                    if (on) Text("En uso", color = cs.primary) else if (e != null) Button(onClick = { SkinStore.select(e) }) { Text("Usar") }
                }
                else -> {
                    val on = Premium.equipped(item.kind) == item.cosmetic.id
                    if (on) OutlinedButton(onClick = { Premium.equip(item.kind, "none") }) { Text("Quitar") }
                    else Button(onClick = { Premium.equip(item.kind, item.cosmetic.id) }) { Text("Equipar") }
                }
            }
        }
    }
}
