package com.ghost.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.ghost.launcher.premium.Cosmetic
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.theme.Palettes
import com.ghost.launcher.theme.ThemeStore

/** Ghost Free vs Ghost Premium. Premium es solo apariencia: nada esencial queda bloqueado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumScreen() {
    val cs = MaterialTheme.colorScheme
    var msg by remember { mutableStateOf<String?>(null) }
    val locked = "Esta opción es de Ghost Premium (solo apariencia)."

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard(Modifier.fillMaxWidth().enter(0)) {
            Text(if (Premium.active) "💎 Ghost Premium activo" else "Ghost Free", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Text("Ghost Free (siempre gratis)", fontWeight = FontWeight.Bold)
            Text(
                "Acceso completo al launcher · descargar versiones · mods, modpacks, shaders y texturas · cambiar y subir skins propias · personalizar la interfaz.",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            Text("Ghost Premium (solo apariencia)", fontWeight = FontWeight.Bold)
            Text(
                "Temas exclusivos · efectos de fondo y animaciones · marcos de perfil · insignias · skins decorativas adicionales.",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            if (!Premium.active) {
                Text(
                    "La compra todavía no está disponible: requiere integrar Google Play Billing o un servidor de licencias.",
                    fontSize = 13.sp
                )
            }
            if (Settings.devMode) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = { Premium.updateActive(!Premium.active) }) {
                    Text(if (Premium.active) "Desactivar Premium (modo desarrollador)" else "Activar Premium local (modo desarrollador)")
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth().enter(1)) {
            Text("Temas exclusivos", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Palettes.premiumThemes.forEach { p ->
                Surface(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable {
                        if (Premium.active) { ThemeStore.setTheme(p.id); msg = null } else msg = locked
                    },
                    shape = RoundedCornerShape(14.dp), color = p.surface,
                    border = BorderStroke(if (ThemeStore.themeId == p.id) 2.dp else 1.dp, if (ThemeStore.themeId == p.id) p.primary else cs.outline)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(p.bg, p.primary, p.text).forEach {
                            Surface(Modifier.size(24.dp), shape = CircleShape, color = it, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))) {}
                            Spacer(Modifier.size(6.dp))
                        }
                        Text(p.name, color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        Text(if (Premium.active) (if (ThemeStore.themeId == p.id) "Activo" else "") else "🔒", color = p.primary)
                    }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth().enter(2)) {
            Text("Marco de perfil", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarFrame(if (Premium.active) Premium.frame else "none", 84.dp) {
                    SkinHead(SkinStore.bitmap(SkinStore.current()), Modifier.fillMaxSize())
                }
                Spacer(Modifier.size(12.dp))
                Text(Premium.badgeText ?: "Sin insignia", color = cs.primary, fontWeight = FontWeight.Bold)
            }
            CosmeticRow(Premium.frames, Premium.frame) { c -> if (Premium.canUse(c)) Premium.chooseFrame(c) else msg = locked }
            Text("Insignia", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            CosmeticRow(Premium.badges, Premium.badge) { c -> if (Premium.canUse(c)) Premium.chooseBadge(c) else msg = locked }
            Text("Efecto de fondo", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            CosmeticRow(Premium.bgEffects, Premium.bgEffect) { c -> if (Premium.canUse(c)) Premium.chooseBg(c) else msg = locked }
            if (Settings.reduceEffects) {
                Text("Los efectos de fondo no se animan mientras \"Reducir efectos\" esté activo.", color = cs.onSurfaceVariant, fontSize = 12.sp)
            }
        }

        if (msg != null) {
            GlassCard(Modifier.fillMaxWidth()) { Text(msg!!, fontSize = 13.sp) }
        }
        OutlinedButton(onClick = { msg = null }, modifier = Modifier.padding(bottom = 16.dp)) { Text("Entendido") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CosmeticRow(list: List<Cosmetic>, selected: String, onPick: (Cosmetic) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { c ->
            val lock = c.premium && !Premium.active
            FilterChip(selected == c.id, { onPick(c) }, { Text(c.name + if (lock) " 🔒" else "") })
        }
    }
}
