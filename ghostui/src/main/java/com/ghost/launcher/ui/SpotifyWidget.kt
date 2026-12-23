package com.ghost.launcher.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ghost.launcher.spotify.Spotify
import com.ghost.launcher.theme.GlassCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Widget de Spotify para Inicio: canción actual, portada, progreso y controles permitidos. */
@Composable
fun SpotifyWidget(index: Int) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var compact by remember { mutableStateOf(false) }
    var tick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Spotify.connected) {
        while (Spotify.connected) {
            try { Spotify.refreshNow() } catch (e: CancellationException) { throw e } catch (e: Exception) { }
            delay(5000)
        }
    }
    LaunchedEffect(Spotify.now) {
        while (Spotify.now?.playing == true) {
            tick = System.currentTimeMillis()
            delay(1000)
        }
    }

    GlassCard(Modifier.fillMaxWidth().enter(index)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Spotify", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (Spotify.connected) TextButton(onClick = { compact = !compact }) { Text(if (compact) "Ampliar" else "Compacto") }
        }
        when {
            Spotify.clientId.isBlank() -> Text(
                "Configura tu Client ID de Spotify en Ajustes para conectar tu cuenta (API oficial).",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )
            !Spotify.connected -> {
                Text("Conecta tu cuenta para ver qué suena. Solo se leen los permisos que Spotify te muestra.", color = cs.onSurfaceVariant, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Spotify.authUrl()))) }) { Text("Conectar Spotify") }
            }
            else -> {
                val n = Spotify.now
                if (n == null) {
                    Text("No hay nada sonando ahora mismo.", color = cs.onSurfaceVariant, fontSize = 13.sp)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!compact) {
                            Box(Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = 0.15f))) {
                                if (n.cover != null) AsyncImage(n.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                            Spacer(Modifier.size(12.dp))
                        }
                        Column {
                            Text(n.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(n.artist, color = cs.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (!compact && n.durationMs > 0) {
                        val elapsed = if (n.playing) n.progressMs + (maxOf(tick, n.fetchedAt) - n.fetchedAt) else n.progressMs
                        LinearProgressIndicator(
                            progress = { (elapsed.toFloat() / n.durationMs).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        OutlinedButton(onClick = { scope.launch { Spotify.control("previous") } }) { Text("⏮") }
                        OutlinedButton(onClick = { scope.launch { Spotify.control(if (n.playing) "pause" else "play") } }) { Text(if (n.playing) "⏸" else "▶") }
                        OutlinedButton(onClick = { scope.launch { Spotify.control("next") } }) { Text("⏭") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        val i = ctx.packageManager.getLaunchIntentForPackage("com.spotify.music")
                            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com"))
                        ctx.startActivity(i)
                    }) { Text("Abrir Spotify") }
                    TextButton(onClick = { Spotify.disconnect() }) { Text("Desconectar") }
                }
            }
        }
        if (Spotify.message != null) Text(Spotify.message!!, color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
