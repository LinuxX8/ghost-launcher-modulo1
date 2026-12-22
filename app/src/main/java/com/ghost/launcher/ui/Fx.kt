package com.ghost.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.core.Settings
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.theme.ElectricBlue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Fondo vivo: luces ambientales que se mueven despacio. Con "reducir efectos" queda quieto. */
@Composable
fun AmbientBackground(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val fx = Settings.fx
    val tr = rememberInfiniteTransition(label = "ambient")
    val anim by tr.animateFloat(
        0f, 1f, infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Restart), label = "phase"
    )
    val phase = if (fx) anim else 0.15f
    val effect = Premium.effectiveBg
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val a = (phase * 2f * PI).toFloat()
        val r = maxOf(w, h) * 0.65f
        fun blob(color: Color, cx: Float, cy: Float, alpha: Float) {
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), Offset(cx, cy), r),
                radius = r, center = Offset(cx, cy)
            )
        }
        blob(cs.primary, w * (0.2f + 0.12f * sin(a)), h * (0.18f + 0.08f * cos(a)), 0.28f)
        blob(ElectricBlue, w * (0.85f + 0.08f * cos(a * 1.3f)), h * (0.55f + 0.10f * sin(a * 0.9f)), 0.20f)
        blob(Color(0xFF6D28D9), w * (0.35f + 0.10f * cos(a * 0.7f)), h * (0.95f + 0.05f * sin(a)), 0.22f)

        if (fx && effect == "particles") {
            for (i in 0 until 26) {
                val sp = 0.4f + (i % 5) * 0.15f
                val y = h * (1f - ((phase * sp * 4f + i * 0.071f) % 1f))
                val x = w * ((i * 0.137f) % 1f) + 14f * sin(a * 2f + i)
                drawCircle(Color.White.copy(alpha = 0.10f + (i % 4) * 0.04f), radius = 1.5f + (i % 3), center = Offset(x, y))
            }
        }
        if (fx && effect == "aurora") {
            for (i in 0 until 3) {
                val x0 = w * (0.1f + 0.35f * i) + 40f * sin(a + i)
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, (if (i == 1) ElectricBlue else Color(0xFF34D399)).copy(alpha = 0.14f), Color.Transparent)
                    ),
                    topLeft = Offset(x0, 0f), size = Size(w * 0.28f, h)
                )
            }
        }
    }
}

/** Efecto al presionar: se encoge con un pequeño rebote. */
fun Modifier.pressable(onClick: () -> Unit): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onTap = { onClick() }
            )
        }
}

/** Entrada escalonada: aparece subiendo y con fundido. Sin animación si se reducen los efectos. */
fun Modifier.enter(index: Int = 0): Modifier = composed {
    val fx = Settings.fx
    val a = remember { Animatable(if (fx) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (fx) a.animateTo(1f, tween(450, delayMillis = (index * 70).coerceAtMost(560), easing = FastOutSlowInEasing))
    }
    this.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 40f
    }
}

/** Botón PLAY: resplandor que respira, brillo que lo recorre y rebote al tocar. */
@Composable
fun PlayButton(label: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val tr = rememberInfiniteTransition(label = "play")
    val glow by tr.animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow"
    )
    val sweep by tr.animateFloat(
        -0.5f, 1.5f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "sweep"
    )
    val dots by tr.animateFloat(
        0f, 3.99f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "dots"
    )
    val g = if (Settings.fx && enabled) glow else 0.4f
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier
            .height(64.dp)
            .pressable { if (enabled && !busy) onClick() }
            .drawBehind {
                for (i in 1..5) {
                    val e = i * 4.dp.toPx()
                    drawRoundRect(
                        cs.primary.copy(alpha = (g * 0.16f / i)),
                        topLeft = Offset(-e, -e),
                        size = Size(size.width + 2 * e, size.height + 2 * e),
                        cornerRadius = CornerRadius(32.dp.toPx() + e)
                    )
                }
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    if (enabled) listOf(cs.primary, ElectricBlue) else listOf(Color(0xFF3A3A48), Color(0xFF2A2A36))
                )
            )
            .drawWithContent {
                drawContent()
                if (Settings.fx && enabled) {
                    val x = sweep * size.width
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                            Offset(x - 120f, 0f), Offset(x + 120f, size.height)
                        )
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (busy) "Preparando" + ".".repeat(dots.toInt()) else "▶  $label",
                color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, letterSpacing = 3.sp
            )
        }
    }
}

/** Marco de perfil animado (Premium) o un aro simple. */
@Composable
fun AvatarFrame(frameId: String, size: Dp, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tr = rememberInfiniteTransition(label = "frame")
    val angle by tr.animateFloat(
        0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "angle"
    )
    val brush: Brush = when (frameId) {
        "neon" -> Brush.sweepGradient(listOf(Color(0xFF8B5CF6), ElectricBlue, Color(0xFFD946EF), Color(0xFF8B5CF6)))
        "aurora" -> Brush.sweepGradient(listOf(Color(0xFF34D399), ElectricBlue, Color(0xFF8B5CF6), Color(0xFF34D399)))
        "gold" -> Brush.sweepGradient(listOf(Color(0xFFF5B301), Color(0xFFFFF2B0), Color(0xFFB47B00), Color(0xFFF5B301)))
        else -> SolidColor(cs.primary.copy(alpha = 0.5f))
    }
    val rot = if (Settings.fx && frameId != "none") angle else 0f
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            rotate(rot) { drawCircle(brush, style = Stroke(width = 4.dp.toPx())) }
        }
        Box(Modifier.size(size - 12.dp).clip(CircleShape)) { content() }
    }
}
