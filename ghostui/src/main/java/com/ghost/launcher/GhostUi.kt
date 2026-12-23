package com.ghost.launcher

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.ghost.launcher.auth.AccountStore
import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.core.Settings
import com.ghost.launcher.downloads.Downloads
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.theme.GhostTheme
import com.ghost.launcher.theme.ThemeStore
import com.ghost.launcher.ui.AmbientBackground
import com.ghost.launcher.ui.AppShell
import com.ghost.launcher.ui.LoginScreen
import com.ghost.launcher.ui.Splash
import com.ghost.launcher.versions.ProfileStore
import java.io.File

/** Recibe el progreso real del motor (descarga, runtime, etc.). text == null significa que terminó. */
fun interface GhostProgress {
    fun onProgress(text: String?, percent: Int)
}

/**
 * Lo que Ghost necesita del motor que ejecuta Minecraft. Lo implementa el motor (Amethyst) en Java;
 * en la app independiente se usa [NoEngine] y JUGAR solo prepara el lanzamiento.
 */
interface GhostEngine {
    fun isAvailable(): Boolean
    /** Carpeta .minecraft del motor (versions, libraries, assets). */
    fun gameDir(): File?
    fun setProgressListener(listener: GhostProgress?)
    /**
     * Guarda la cuenta, selecciona el perfil y pide al motor que descargue lo que falte y arranque el juego.
     * Devuelve null si el motor aceptó la orden, o un mensaje de error.
     */
    fun launch(
        profileKey: String, profileName: String, versionId: String, jvmArgs: String, ramMb: Int,
        instanceDir: File, accountName: String, accountUuid: String, mcToken: String,
        refreshToken: String, expiresAtMs: Long, isLocal: Boolean
    ): String?
    /** Muestra las pantallas clásicas del motor (renderizador, controles…). */
    fun openClassic()
}

object NoEngine : GhostEngine {
    override fun isAvailable() = false
    override fun gameDir(): File? = null
    override fun setProgressListener(listener: GhostProgress?) {}
    override fun launch(
        profileKey: String, profileName: String, versionId: String, jvmArgs: String, ramMb: Int,
        instanceDir: File, accountName: String, accountUuid: String, mcToken: String,
        refreshToken: String, expiresAtMs: Long, isLocal: Boolean
    ): String? = "No hay motor de ejecución en esta versión."
    override fun openClassic() {}
}

object GhostUi {
    @Volatile
    var engine: GhostEngine = NoEngine
        private set

    /** Progreso del motor para mostrarlo en Inicio. */
    var progressText by mutableStateOf<String?>(null)
        private set
    var progressPercent by mutableIntStateOf(-1)
        private set

    private var inited = false
    private var view: ComposeView? = null

    @JvmStatic
    fun init(ctx: Context, eng: GhostEngine = NoEngine) {
        if (inited) return
        inited = true
        engine = eng
        GLog.init(ctx)
        Settings.init(ctx)
        Downloads.init(ctx)
        ThemeStore.init(ctx)
        ProfileStore.init(ctx, eng.gameDir())
        RecentActivity.init(ctx)
        Premium.init(ctx)
        com.ghost.launcher.store.Wallet.init(ctx)
        com.ghost.launcher.servers.ServerStore.init(ctx)
        com.ghost.launcher.client.GhostClient.init(ctx)
        com.ghost.launcher.spotify.Spotify.init(ctx)
        com.ghost.launcher.store.Missions.init(ctx)
        AccountStore.init(ctx)
        SkinStore.init(ctx)
        eng.setProgressListener { text, percent ->
            progressText = text
            progressPercent = percent
        }
    }

    /** Añade la interfaz de Ghost encima de una Activity existente del motor. */
    @JvmStatic
    fun install(activity: Activity, eng: GhostEngine) {
        if (Build.VERSION.SDK_INT < 26) return // La interfaz Ghost necesita Android 8.0 o superior
        init(activity.applicationContext, eng)
        val v = ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { GhostTheme { GhostRoot() } }
        }
        view = v
        activity.addContentView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    @JvmStatic
    fun setVisible(visible: Boolean) {
        view?.visibility = if (visible) View.VISIBLE else View.GONE
    }
}

/** Raíz de la interfaz: fondo, bienvenida, inicio de sesión y navegación. */
@Composable
fun GhostRoot() {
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
            LaunchedEffect(Unit) { com.ghost.launcher.store.Missions.emit("app_open") }
            LaunchedEffect(AccountStore.activeUuid) { SkinStore.syncAccount(AccountStore.active) }
            when {
                splash -> Splash { splash = false }
                needLogin -> LoginScreen()
                else -> AppShell()
            }
        }
    }
}
