package com.ghost.launcher.spotify

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/** Recibe la vuelta de Spotify (ghostlauncher://spotify) y termina la conexión. */
class SpotifyCallbackActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Spotify.init(applicationContext)
        val data = intent?.data
        if (data == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            try {
                Spotify.handleRedirect(data)
            } finally {
                finish()
            }
        }
    }
}
