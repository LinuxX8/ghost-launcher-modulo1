package com.ghost.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Logo del fantasma dibujado con Canvas (sin imágenes externas). */
@Composable
fun GhostLogo(modifier: Modifier, body: Color, eye: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val base = h * 0.86f
        val seg = w / 4f
        val p = Path().apply {
            moveTo(0f, w / 2f)
            arcTo(Rect(0f, 0f, w, w), 180f, 180f, false)
            lineTo(w, base)
            for (i in 0 until 4) {
                val x = w - i * seg
                quadraticBezierTo(x - seg / 2f, 2f * h - base, x - seg, base)
            }
            lineTo(0f, w / 2f)
            close()
        }
        drawPath(p, body)
        drawCircle(eye, w * 0.075f, Offset(w * 0.35f, w * 0.46f))
        drawCircle(eye, w * 0.075f, Offset(w * 0.65f, w * 0.46f))
        drawCircle(eye, w * 0.045f, Offset(w * 0.5f, w * 0.64f))
    }
}

@Composable
fun Splash(onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val appear = remember { Animatable(0f) }
    val inf = rememberInfiniteTransition(label = "splash")
    val floatY by inf.animateFloat(
        -10f, 10f,
        infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "y"
    )
    val glow by inf.animateFloat(
        0.25f, 0.6f,
        infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "glow"
    )
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        launch { appear.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        val steps = 40
        repeat(steps) {
            progress = (it + 1f) / steps
            delay(45)
        }
        delay(150)
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onDone() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(280.dp)
                .alpha(glow * appear.value)
                .background(Brush.radialGradient(listOf(cs.primary, Color.Transparent)), CircleShape)
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GhostLogo(
                Modifier
                    .size(110.dp)
                    .offset(y = floatY.dp)
                    .graphicsLayer {
                        alpha = appear.value
                        scaleX = 0.6f + 0.4f * appear.value
                        scaleY = 0.6f + 0.4f * appear.value
                    },
                cs.onBackground, cs.background
            )
            Spacer(Modifier.height(32.dp))
            Text(
                "GHOST LAUNCHER",
                fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 6.sp,
                modifier = Modifier.alpha(appear.value)
            )
            Spacer(Modifier.height(6.dp))
            Text("Minecraft Java para Android", color = cs.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(28.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.width(180.dp).clip(RoundedCornerShape(4.dp)),
                color = cs.primary,
                trackColor = cs.outline
            )
            Spacer(Modifier.height(10.dp))
            Text("Toca para saltar", color = cs.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}
