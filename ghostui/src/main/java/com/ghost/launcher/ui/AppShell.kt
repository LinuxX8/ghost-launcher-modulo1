package com.ghost.launcher.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.skin.SkinStore
import kotlinx.coroutines.launch

enum class Section(val title: String, val emoji: String) {
    HOME("Inicio", "🏠"),
    VERSIONS("Versiones", "🚀"),
    MODS("Mods", "🧩"),
    MODPACKS("Modpacks", "📦"),
    SHADERS("Shaders", "🌅"),
    TEXTURES("Texturas", "🎨"),
    SERVERS("Multijugador", "🌐"),
    CLIENT("Ghost Client", "🧩"),
    FILES("Archivos", "📁"),
    SKINS("Skins", "🧍"),
    THEMES("Temas", "✨"),
    STORE("Ghost Store", "🛒"),
    SETTINGS("Ajustes", "⚙️"),
    PROFILE("Perfil", "👤"),
    DOWNLOADS("Descargas", "⬇️")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell() {
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    BoxWithConstraints {
        val wide = maxWidth >= 840.dp
        val select: (Section) -> Unit = { s ->
            section = s
            scope.launch { drawerState.close() }
        }
        val main: @Composable () -> Unit = {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        title = { Text(section.title, fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            if (!wide) {
                                IconButton({ scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Default.Menu, contentDescription = "Menú")
                                }
                            }
                        },
                        actions = {
                            Box(Modifier.padding(end = 12.dp).pressable { select(Section.PROFILE) }) {
                                AvatarFrame(Premium.effectiveFrame, 42.dp) {
                                    SkinHead(SkinStore.bitmap(SkinStore.current()), Modifier.fillMaxSize())
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            titleContentColor = cs.onBackground,
                            navigationIconContentColor = cs.onBackground
                        )
                    )
                }
            ) { pad ->
                Box(Modifier.padding(pad)) {
                    AnimatedContent(
                        targetState = section,
                        transitionSpec = {
                            if (com.ghost.launcher.core.Settings.fx) {
                                (fadeIn(tween(320)) + slideInHorizontally(tween(320)) { it / 10 } + scaleIn(tween(320), initialScale = 0.96f)) togetherWith
                                    (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 1.02f))
                            } else {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            }
                        },
                        label = "section"
                    ) { s -> SectionContent(s, select) }
                }
            }
        }
        if (wide) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(Modifier.width(260.dp)) { DrawerItems(section, select) }
                },
                content = main
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = { ModalDrawerSheet { DrawerItems(section, select) } },
                content = main
            )
        }
    }
}

@Composable
private fun DrawerItems(current: Section, onSelect: (Section) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
        Row(
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GhostLogo(Modifier.size(36.dp), cs.primary, cs.surface)
            Column {
                Text("GHOST", fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp, fontSize = 18.sp)
                Text(currentPlayer().name, color = cs.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Section.values().forEach { s ->
            NavigationDrawerItem(
                label = { Text(s.title) },
                icon = { Text(s.emoji) },
                selected = s == current,
                onClick = { onSelect(s) },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun SectionContent(s: Section, go: (Section) -> Unit) {
    when (s) {
        Section.HOME -> HomeScreen(go)
        Section.THEMES -> ThemesScreen()
        Section.DOWNLOADS -> DownloadsScreen()
        Section.SETTINGS -> SettingsScreen(go)
        Section.VERSIONS -> VersionsScreen()
        Section.MODS -> ModrinthScreen(listOf("mod" to "Mods"))
        Section.MODPACKS -> ModrinthScreen(listOf("modpack" to "Modpacks"))
        Section.SHADERS -> ModrinthScreen(listOf("shader" to "Shaders"))
        Section.TEXTURES -> ModrinthScreen(listOf("resourcepack" to "Resource packs", "datapack" to "Data packs"))
        Section.SERVERS -> MultiplayerScreen()
        Section.CLIENT -> ClientScreen()
        Section.FILES -> FilesScreen()
        Section.SKINS -> SkinsScreen()
        Section.STORE -> StoreScreen()
        Section.PROFILE -> ProfileScreen(go)
    }
}
