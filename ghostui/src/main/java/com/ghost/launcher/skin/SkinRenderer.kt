package com.ghost.launcher.skin

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class SkinAnim { IDLE, WALK }

/** Una cara de un cubo ya proyectada a pantalla, lista para pintar con su textura. */
private class Quad(
    val depth: Float,
    val dst: FloatArray,   // TL, TR, BR, BL (x,y)
    val src: FloatArray    // TL, TR, BL en píxeles de la skin
)

private class Part(
    val u: Int, val v: Int, val w: Int, val h: Int, val d: Int,
    val cx: Float, val cy: Float, val cz: Float,
    val inflate: Float,
    val pivotY: Float,
    val swingKey: Int  // 0 sin giro, 1 brazo/pierna derecha, -1 izquierda
)

/**
 * Personaje de Minecraft en 3D dibujado con Canvas (proyección ortográfica, caras texturizadas).
 * Soporta modelo clásico (Steve) y delgado (Alex), capa exterior, giro con el dedo,
 * animación de reposo y de caminar. Las skins antiguas 64x32 se muestran sin capa exterior.
 */
@Composable
fun SkinViewer(
    skin: Bitmap,
    slim: Boolean,
    anim: SkinAnim,
    modifier: Modifier = Modifier,
    autoRotate: Boolean = true,
    animate: Boolean = true
) {
    var time by remember { mutableFloatStateOf(0f) }
    var yaw by remember { mutableFloatStateOf(-25f) }
    var dragging by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(animate, autoRotate) {
        if (!animate) return@LaunchedEffect
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1_000_000_000f
                    time += dt
                    if (autoRotate && dragging == 0f) yaw += dt * 22f
                }
                last = now
            }
        }
    }

    val paint = remember { Paint().apply { isFilterBitmap = false; isAntiAlias = false } }
    val matrix = remember { Matrix() }
    val path = remember { Path() }
    val legacy = skin.height < 64

    Canvas(
        modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { dragging = 1f },
                onDragEnd = { dragging = 0f },
                onDragCancel = { dragging = 0f }
            ) { change, drag ->
                change.consume()
                yaw += drag.x * 0.6f
            }
        }
    ) {
        val t = time
        val armW = if (slim) 3 else 4
        val armC = if (slim) 5.5f else 6f

        // Ángulos de las extremidades según la animación
        val walking = anim == SkinAnim.WALK
        val swing = if (walking) sin(t * 6f) * 38f else sin(t * 1.6f) * 4f
        val bob = if (walking) abs(sin(t * 6f)) * 0.8f else sin(t * 1.6f) * 0.25f

        val parts = listOf(
            // Cabeza y capa
            Part(0, 0, 8, 8, 8, 0f, 28f, 0f, 0f, 24f, 2),
            Part(32, 0, 8, 8, 8, 0f, 28f, 0f, 0.5f, 24f, 2),
            // Torso
            Part(16, 16, 8, 12, 4, 0f, 18f, 0f, 0f, 18f, 0),
            Part(16, 32, 8, 12, 4, 0f, 18f, 0f, 0.25f, 18f, 0),
            // Brazo derecho (a la izquierda del espectador) e izquierdo
            Part(40, 16, armW, 12, 4, -armC, 18f, 0f, 0f, 22f, 1),
            Part(40, 32, armW, 12, 4, -armC, 18f, 0f, 0.25f, 22f, 1),
            Part(if (legacy) 40 else 32, if (legacy) 16 else 48, armW, 12, 4, armC, 18f, 0f, 0f, 22f, -1),
            Part(48, 48, armW, 12, 4, armC, 18f, 0f, 0.25f, 22f, -1),
            // Piernas
            Part(0, 16, 4, 12, 4, -2f, 6f, 0f, 0f, 12f, -1),
            Part(0, 32, 4, 12, 4, -2f, 6f, 0f, 0.25f, 12f, -1),
            Part(if (legacy) 0 else 16, if (legacy) 16 else 48, 4, 12, 4, 2f, 6f, 0f, 0f, 12f, 1),
            Part(0, 48, 4, 12, 4, 2f, 6f, 0f, 0.25f, 12f, 1)
        )

        val yawRad = Math.toRadians(yaw.toDouble()).toFloat()
        val cy = cos(yawRad)
        val sy = sin(yawRad)
        val tilt = Math.toRadians(12.0).toFloat()
        val ct = cos(tilt)
        val st = sin(tilt)
        val scale = min(size.width / 22f, size.height / 36f)
        val ox = size.width / 2f
        val oy = size.height / 2f

        fun project(x0: Float, y0: Float, z0: Float, ang: Float, pivY: Float, pivZ: Float, out: FloatArray, idx: Int): Float {
            // giro de la extremidad sobre el eje X alrededor de su articulación
            val ca = cos(ang)
            val sa = sin(ang)
            val dy = y0 - pivY
            val dz = z0 - pivZ
            val y1 = pivY + dy * ca - dz * sa + bob
            val z1 = pivZ + dy * sa + dz * ca
            // giro del personaje sobre Y
            val x2 = x0 * cy + z1 * sy
            val z2 = -x0 * sy + z1 * cy
            // inclinación de cámara
            val y3 = (y1 - 16f) * ct - z2 * st
            val z3 = (y1 - 16f) * st + z2 * ct
            out[idx] = ox + x2 * scale
            out[idx + 1] = oy - y3 * scale
            return z3
        }

        val quads = ArrayList<Quad>(72)
        val tmp = FloatArray(8)

        for (p in parts) {
            val ang = when (p.swingKey) {
                0 -> 0f
                2 -> Math.toRadians((sin(t * 1.3f) * 3f).toDouble()).toFloat()
                else -> Math.toRadians((p.swingKey * swing).toDouble()).toFloat()
            }
            val hx = p.w / 2f + p.inflate
            val hy = p.h / 2f + p.inflate
            val hz = p.d / 2f + p.inflate
            val u = p.u.toFloat()
            val v = p.v.toFloat()
            val w = p.w.toFloat()
            val h = p.h.toFloat()
            val d = p.d.toFloat()
            // Cada cara: esquinas TL, TR, BR, BL vistas desde fuera + región de la skin (x, y, ancho, alto)
            val cx = p.cx; val cyy = p.cy; val czz = p.cz
            val defs = arrayOf(
                // frente (+z)
                floatArrayOf(-hx, hy, hz, hx, hy, hz, hx, -hy, hz, -hx, -hy, hz, u + d, v + d, w, h),
                // espalda (-z)
                floatArrayOf(hx, hy, -hz, -hx, hy, -hz, -hx, -hy, -hz, hx, -hy, -hz, u + 2 * d + w, v + d, w, h),
                // lado derecho del personaje (-x)
                floatArrayOf(-hx, hy, -hz, -hx, hy, hz, -hx, -hy, hz, -hx, -hy, -hz, u, v + d, d, h),
                // lado izquierdo del personaje (+x)
                floatArrayOf(hx, hy, hz, hx, hy, -hz, hx, -hy, -hz, hx, -hy, hz, u + d + w, v + d, d, h),
                // arriba (+y)
                floatArrayOf(-hx, hy, -hz, hx, hy, -hz, hx, hy, hz, -hx, hy, hz, u + d, v, w, d),
                // abajo (-y)
                floatArrayOf(-hx, -hy, hz, hx, -hy, hz, hx, -hy, -hz, -hx, -hy, -hz, u + d + w, v, w, d)
            )
            for (f in defs) {
                var depth = 0f
                for (k in 0 until 4) {
                    depth += project(cx + f[k * 3], cyy + f[k * 3 + 1], czz + f[k * 3 + 2], ang, p.pivotY, 0f, tmp, k * 2)
                }
                // Descarte de caras traseras (orientación en pantalla)
                val ax = tmp[2] - tmp[0]
                val ay = tmp[3] - tmp[1]
                val bx = tmp[6] - tmp[0]
                val by = tmp[7] - tmp[1]
                if (ax * by - ay * bx <= 0f) continue
                val sx = f[12]; val sY = f[13]; val sw = f[14]; val sh = f[15]
                quads += Quad(
                    depth / 4f,
                    tmp.copyOf(),
                    floatArrayOf(sx, sY, sx + sw, sY, sx, sY + sh)
                )
            }
        }
        quads.sortBy { it.depth }

        drawIntoCanvas { c ->
            val cv = c.nativeCanvas
            for (q in quads) {
                path.reset()
                path.moveTo(q.dst[0], q.dst[1])
                path.lineTo(q.dst[2], q.dst[3])
                path.lineTo(q.dst[4], q.dst[5])
                path.lineTo(q.dst[6], q.dst[7])
                path.close()
                // La textura se mapea de forma afín: TL, TR, BL de la región -> TL, TR, BL en pantalla
                val dst3 = floatArrayOf(q.dst[0], q.dst[1], q.dst[2], q.dst[3], q.dst[6], q.dst[7])
                matrix.setPolyToPoly(q.src, 0, dst3, 0, 3)
                cv.save()
                cv.clipPath(path)
                cv.drawBitmap(skin, matrix, paint)
                cv.restore()
            }
        }
    }
}
