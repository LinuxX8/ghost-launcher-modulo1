package com.ghost.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ghost.launcher.theme.GhostTheme

/** App independiente: solo la interfaz Ghost, sin motor de ejecución. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GhostTheme { GhostRoot() } }
    }
}
