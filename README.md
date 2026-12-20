# Ghost Launcher (Android)

Launcher de Minecraft Java para Android. Esta es la entrega del **Módulo 2** (incluye todo el Módulo 1):
temas (Ghost, Oscuro, Claro, Feather, Midnight, RGB y personalizado, con fondo de imagen y efecto cristal),
navegación con las 10 secciones, intro animada y un administrador de descargas real
(progreso, velocidad, tiempo restante, pausar, reanudar, cancelar e historial).

## Cómo obtener el APK (sin Android Studio)

1. Usa el repositorio público `LinuxX8/ghost-launcher-modulo1`.
2. El proyecto ya incluye todo el contenido necesario, incluida la carpeta oculta `.github`.
   - Desde una computadora: arrastra los archivos en "Add file > Upload files".
   - Con git: `git init && git add . && git commit -m "Modulo 1" && git branch -M main && git remote add origin <URL> && git push -u origin main`
3. Entra a la pestaña **Actions**. El flujo **Build APK** corre solo (tarda unos 5 a 10 minutos).
4. Al terminar abre la ejecución y baja el archivo **GhostLauncher-APK** (un zip con `GhostLauncher-debug.apk` y `GhostLauncher-release.apk`).
5. Instala el APK en tu Android (permite "instalar apps de orígenes desconocidos").

Si el flujo falla, copia el error del paso que salió en rojo y pásamelo para corregirlo.

## Módulo 2: Versiones
- Lista oficial de Mojang (releases, snapshots y antiguas) con buscador; usa la última copia guardada si no hay internet.
- Perfiles con versión de Minecraft, cargador (Vanilla, Fabric, Quilt, Forge, NeoForge), RAM y argumentos de JVM. Se pueden editar después.
- Instalación con progreso: cliente, librerías y recursos, con verificación SHA-1; si se corta, reintentar salta lo ya descargado.
- Fabric y Quilt quedan instalados por completo. Forge y NeoForge descargan su instalador oficial; se ejecutará cuando exista el runtime de Java (módulo de lanzamiento).
- Los archivos del juego van en `Android/data/com.ghost.launcher/files/game`.

## Actualizaciones
El actualizador ya está configurado para consultar `LinuxX8/ghost-launcher-modulo1`.
Para publicar una versión: crea una etiqueta `v0.1.0` (Releases > Draft a new release) y el flujo adjunta los APK.

## Límites actuales
- Las descargas corren mientras la app está abierta (sin servicio en segundo plano todavía).
- El APK "release" está firmado con la llave de debug: sirve para instalar, no para Play Store.
- Las librerías nativas (.so para ARM) y el arranque del juego llegan en el módulo de lanzamiento.
- Mods, Modpacks, Shaders/Texturas y Perfil se construyen en los módulos 3 a 6.
