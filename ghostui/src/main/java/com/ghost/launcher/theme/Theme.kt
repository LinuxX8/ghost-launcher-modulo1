package com.ghost.launcher.theme

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import java.io.File

data class GhostPalette(
    val id: String,
    val name: String,
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val primary: Color,
    val text: Color,
    val muted: Color,
    val rgb: Boolean = false
)

object Palettes {
    val ghost = GhostPalette("ghost", "Ghost", true, Color(0xFF0A0A0F), Color(0xFF16121F), Color(0xFF8B5CF6), Color(0xFFFFFFFF), Color(0xFFA1A1B5))
    val dark = GhostPalette("dark", "Oscuro", true, Color(0xFF0F1115), Color(0xFF181C24), Color(0xFF4ADE80), Color(0xFFF2F4F8), Color(0xFF9AA4B5))
    val light = GhostPalette("light", "Claro", false, Color(0xFFF4F5F9), Color(0xFFFFFFFF), Color(0xFF7C3AED), Color(0xFF11151C), Color(0xFF5A6577))
    val feather = GhostPalette("feather", "Feather", true, Color(0xFF11141B), Color(0xFF1A1F2B), Color(0xFF4F8CFF), Color(0xFFEEF2FA), Color(0xFF8D99AE))
    val midnight = GhostPalette("midnight", "Midnight", true, Color(0xFF050816), Color(0xFF0C1230), Color(0xFF22D3EE), Color(0xFFE6F6FF), Color(0xFF7F93B5))
    val rgb = GhostPalette("rgb", "RGB", true, Color(0xFF08080C), Color(0xFF13131A), Color(0xFFFF0066), Color(0xFFFFFFFF), Color(0xFFA1A1B5), rgb = true)

    val all = listOf(ghost, dark, light, feather, midnight, rgb)

    /** Temas exclusivos de Ghost Premium (solo apariencia). */
    val premiumThemes = listOf(
        GhostPalette("aurora", "Aurora", true, Color(0xFF050B14), Color(0xFF0E1A2B), Color(0xFF34D399), Color(0xFFEFFFF8), Color(0xFF86B8A8)),
        GhostPalette("eclipse", "Eclipse", true, Color(0xFF08040F), Color(0xFF160A24), Color(0xFFD946EF), Color(0xFFFFF1FF), Color(0xFFB08ABF)),
        GhostPalette("sakura", "Sakura", true, Color(0xFF120810), Color(0xFF22101E), Color(0xFFFB7185), Color(0xFFFFF1F4), Color(0xFFC79AA5)),
        GhostPalette("goldrush", "Oro negro", true, Color(0xFF0A0804), Color(0xFF1A1408), Color(0xFFF5B301), Color(0xFFFFF8E1), Color(0xFFB8A57A))
    )

    fun custom(hue: Float, dark: Boolean) = GhostPalette(
        id = "custom", name = "Personalizado", dark = dark,
        bg = if (dark) Color.hsv(hue, 0.35f, 0.08f) else Color.hsv(hue, 0.05f, 0.97f),
        surface = if (dark) Color.hsv(hue, 0.35f, 0.14f) else Color(0xFFFFFFFF),
        primary = Color.hsv(hue, 0.65f, 0.95f),
        text = if (dark) Color(0xFFFFFFFF) else Color(0xFF11151C),
        muted = if (dark) Color(0xFFB0B0C0) else Color(0xFF5A6577)
    )
}

/** Guarda y expone el tema elegido, los colores personalizados y el fondo de imagen. */
object ThemeStore {
    private lateinit var prefs: SharedPreferences
    private lateinit var bgFile: File

    var themeId by mutableStateOf("ghost")
        private set
    var customHue by mutableFloatStateOf(270f)
        private set
    var customDark by mutableStateOf(true)
        private set
    var glass by mutableStateOf(true)
        private set
    var background by mutableStateOf<ImageBitmap?>(null)
        private set

    val palette: GhostPalette
        get() = if (themeId == "custom") Palettes.custom(customHue, customDark)
        else Palettes.all.firstOrNull { it.id == themeId }
                ?: Palettes.premiumThemes.firstOrNull { it.id == themeId && com.ghost.launcher.premium.Premium.owns("theme:${it.id}") }
                ?: Palettes.ghost

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("theme", Context.MODE_PRIVATE)
        bgFile = File(ctx.filesDir, "background.img")
        themeId = prefs.getString("id", "ghost") ?: "ghost"
        customHue = prefs.getFloat("hue", 270f)
        customDark = prefs.getBoolean("cdark", true)
        glass = prefs.getBoolean("glass", true)
        background = loadBackground()
    }

    fun setTheme(id: String) {
        com.ghost.launcher.store.Missions.emit("theme_changed")
        themeId = id
        prefs.edit().putString("id", id).apply()
    }

    fun setHue(h: Float) {
        customHue = h
        themeId = "custom"
        prefs.edit().putFloat("hue", h).putString("id", "custom").apply()
    }

    fun updateCustomDark(v: Boolean) {
        customDark = v
        themeId = "custom"
        prefs.edit().putBoolean("cdark", v).putString("id", "custom").apply()
    }

    fun updateGlass(v: Boolean) {
        glass = v
        prefs.edit().putBoolean("glass", v).apply()
    }

    fun setBackground(ctx: Context, uri: Uri) {
        runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                bgFile.outputStream().use { out -> input.copyTo(out) }
            }
            background = loadBackground()
        }
    }

    fun clearBackground() {
        bgFile.delete()
        background = null
    }

    private fun loadBackground(): ImageBitmap? {
        if (!bgFile.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(bgFile.path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1600) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(bgFile.path, opts)?.asImageBitmap()
    }
}

@Composable
fun GhostTheme(content: @Composable () -> Unit) {
    val base = ThemeStore.palette
    if (base.rgb) {
        // El tema RGB anima el color principal: gasta un poco más de batería
        val t = rememberInfiniteTransition(label = "rgb")
        val hue by t.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(10000, easing = LinearEasing), RepeatMode.Restart),
            label = "hue"
        )
        ThemedContent(base, Color.hsv(hue, 0.75f, 1f), content)
    } else {
        ThemedContent(base, base.primary, content)
    }
}

@Composable
private fun ThemedContent(base: GhostPalette, primary: Color, content: @Composable () -> Unit) {
    val onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White
    val scheme: ColorScheme = (if (base.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primary,
        onPrimary = onPrimary,
        background = base.bg,
        onBackground = base.text,
        surface = base.surface,
        onSurface = base.text,
        surfaceVariant = base.surface,
        onSurfaceVariant = base.muted,
        outline = base.muted.copy(alpha = 0.4f),
        secondaryContainer = primary.copy(alpha = 0.18f),
        onSecondaryContainer = base.text
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Azul eléctrico: color secundario de la identidad visual. */
val ElectricBlue = Color(0xFF3B82F6)

/** Tarjeta con efecto cristal (translúcida con borde de luz degradado) o sólida, según el ajuste. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val glass = ThemeStore.glass
    val border = if (glass) {
        BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(cs.primary.copy(alpha = 0.55f), ElectricBlue.copy(alpha = 0.22f), cs.primary.copy(alpha = 0.10f)))
        )
    } else {
        BorderStroke(1.dp, cs.outline)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = cs.surface.copy(alpha = if (glass) 0.58f else 1f),
        border = border,
        shadowElevation = if (glass) 8.dp else 2.dp
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}
