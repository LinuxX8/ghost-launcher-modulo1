package com.ghost.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.ghost.launcher.theme.GhostTheme
import com.ghost.launcher.theme.ThemeStore
import androidx.compose.runtime.LaunchedEffect
import com.ghost.launcher.auth.AccountStore
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.ui.AmbientBackground
import com.ghost.launcher.ui.AppShell
import com.ghost.launcher.ui.LoginScreen
import com.ghost.launcher.ui.Splash

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GhostTheme { Root() } }
    }
}

@Composable
private fun Root() {
    val cs = MaterialTheme.colorScheme
    var splash by rememberSaveable { mutableStateOf(true) }
    CompositionLocalProvider(LocalContentColor provides cs.onBackground) {
        Box(Modifier.fillMaxSize().background(cs.background)) {
            ThemeStore.background?.let { bmp ->
                Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.45f)
                Box(Modifier.fillMaxSize().background(cs.background.copy(alpha = 0.35f)))
            }
            AmbientBackground()
            val needLogin = AccountStore.adding || (AccountStore.active == null && !AccountStore.guest)
            LaunchedEffect(AccountStore.activeUuid) { SkinStore.syncAccount(AccountStore.active) }
            when {
                splash -> Splash { splash = false }
                needLogin -> LoginScreen()
                else -> AppShell()
            }
        }
    }
}
