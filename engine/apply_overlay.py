#!/usr/bin/env python3
"""Aplica la capa de Ghost Launcher sobre una copia de Amethyst-Android.

Uso: python3 apply_overlay.py <carpeta_amethyst> <carpeta_engine>

Si algún ancla no se encuentra (porque Amethyst cambió), el script falla con un mensaje claro
en vez de producir un APK a medias.
"""
import re
import shutil
import sys
from pathlib import Path

am = Path(sys.argv[1])
eng = Path(sys.argv[2])
app = am / "app_pojavlauncher"
java = app / "src/main/java"


def must_replace(path, old, new, count=1):
    s = path.read_text(encoding="utf-8")
    if old not in s:
        sys.exit(f"[overlay] No se encontró el ancla en {path}:\n  {old!r}\nAmethyst cambió: hay que actualizar apply_overlay.py")
    path.write_text(s.replace(old, new, count), encoding="utf-8")


# 1) Puente Java -> motor
dst = java / "net/kdt/pojavlaunch/ghost"
dst.mkdir(parents=True, exist_ok=True)
shutil.copy(eng / "GhostEngineBridge.java", dst / "GhostEngineBridge.java")

# 2) LauncherActivity: expone el selector de cuentas y monta la interfaz Ghost al final de onCreate
la = java / "net/kdt/pojavlaunch/LauncherActivity.java"
must_replace(
    la,
    "    private mcAccountSpinner mAccountSpinner;",
    "    private mcAccountSpinner mAccountSpinner;\n"
    "    public mcAccountSpinner getGhostAccountSpinner() { return mAccountSpinner; }",
)
must_replace(
    la,
    "        mProgressLayout.observe(ProgressLayout.DOWNLOAD_VERSION_LIST);\n    }",
    "        mProgressLayout.observe(ProgressLayout.DOWNLOAD_VERSION_LIST);\n"
    "        com.ghost.launcher.GhostUi.install(this, new net.kdt.pojavlaunch.ghost.GhostEngineBridge(this));\n    }",
)

# 3) El selector de cuentas debe poder recargarse desde fuera
must_replace(
    app / "src/main/java/com/kdt/mcgui/mcAccountSpinner.java",
    "    private void reloadAccounts(boolean fromFiles, int overridePosition){",
    "    public void reloadAccounts(boolean fromFiles, int overridePosition){",
)

# 4) Dependencias de Compose para la interfaz Ghost (el AAR va en app_pojavlauncher/libs)
must_replace(
    app / "build.gradle",
    '    implementation project(":androidnsbypass")',
    "    // --- Ghost Launcher: interfaz Compose ---\n"
    "    implementation platform('androidx.compose:compose-bom:2024.06.00')\n"
    "    implementation 'androidx.compose.ui:ui'\n"
    "    implementation 'androidx.compose.ui:ui-graphics'\n"
    "    implementation 'androidx.compose.foundation:foundation'\n"
    "    implementation 'androidx.compose.material3:material3'\n"
    "    implementation 'androidx.compose.material:material-icons-core'\n"
    "    implementation 'androidx.activity:activity-compose:1.9.0'\n"
    "    implementation 'androidx.core:core-ktx:1.13.1'\n"
    "    implementation 'androidx.lifecycle:lifecycle-runtime-ktx:2.8.2'\n"
    "    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1'\n"
    "    implementation 'com.squareup.okhttp3:okhttp:4.12.0'\n"
    "    implementation 'io.coil-kt:coil-compose:2.6.0'\n"
    '    implementation project(":androidnsbypass")',
)

# 5) Identidad propia: otro applicationId para convivir con Amethyst y nombre Ghost
must_replace(app / "build.gradle", 'applicationId "org.angelauramc.amethyst"', 'applicationId "com.ghost.launcher"')
changed = 0
for f in (app / "src/main/res").glob("values*/strings.xml"):
    s = f.read_text(encoding="utf-8")
    n = re.sub(r'(<string name="app_name"[^>]*>)[^<]*(</string>)', r"\1Ghost Launcher\2", s)
    if n != s:
        f.write_text(n, encoding="utf-8")
        changed += 1
print(f"[overlay] app_name cambiado en {changed} archivos")

# 6) Avisos de licencia
lic = app / "src/main/assets/licenses"
lic.mkdir(parents=True, exist_ok=True)
(lic / "GHOST_NOTICE.txt").write_text(
    "Ghost Launcher es una modificación de Amethyst-Android (LGPLv3), que a su vez deriva de PojavLauncher y Boardwalk.\n"
    "El código fuente de las modificaciones de Ghost está publicado junto a este programa.\n",
    encoding="utf-8",
)
print("[overlay] listo")
