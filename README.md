# Ghost Launcher (Android)

Launcher de Minecraft Java para Android. Entrega **v0.3.0**: rediseño completo (cristal, bordes de luz, fondo vivo,
animaciones y modo de efectos reducidos), personaje 3D con skins, inicio de sesión Microsoft, Modrinth integrado,
perfiles avanzados, ajustes y preparación real del lanzamiento.

## Cómo obtener el APK (sin Android Studio)

1. Usa el repositorio público `LinuxX8/ghost-launcher-modulo1`.
2. El proyecto ya incluye todo el contenido necesario, incluida la carpeta oculta `.github`.
   - Con git: `git init && git add . && git commit -m "v0.3.0" && git branch -M main && git remote add origin <URL> && git push -u origin main`
3. Entra a **Actions**: el flujo **Build APK** corre solo (5 a 10 minutos).
4. Baja el artefacto **GhostLauncher-APK** (`GhostLauncher-debug.apk` y `GhostLauncher-release.apk`) e instálalo.

> Este código se escribió sin poder compilarlo en el equipo donde se generó. Si el flujo falla, copia el error del paso
> en rojo y se corrige. Lo mismo si algo falla al usarlo: Ajustes → Registros → Compartir.

## Qué incluye

**Diseño**: tema oscuro con glassmorphism, bordes luminosos, fondo ambiental animado, transiciones entre secciones,
entrada escalonada de tarjetas, efecto de rebote al presionar y botón JUGAR animado. En Ajustes → *Reducir efectos*
se apaga todo el movimiento (se activa solo en equipos de poca memoria). Responsive para teléfono y tablet.

**Personaje 3D** (Inicio, Perfil y Skins): modelo Steve/Alex con capa exterior, giro con el dedo, animación de reposo y de
caminar. Biblioteca con skins gratis y Premium (decorativas), importar PNG 64×64 desde el dispositivo, favoritas y
aplicar la skin a tu cuenta Microsoft. Las skins propias son siempre gratis.

**Cuentas**: inicio de sesión oficial Microsoft por código de dispositivo (Xbox Live → XSTS → Minecraft), sesión guardada
cifrada con el Android Keystore, varias cuentas, cambiar y cerrar sesión, nombre y UUID. También "Explorar sin iniciar
sesión" (modo invitado: skins, mods, versiones y ajustes; para jugar hace falta una cuenta con Minecraft Java).

**Modrinth** (API oficial): buscar mods, modpacks, shaders, resource packs y data packs; filtrar por versión y cargador del
perfil; ver imagen, descripción, autor y popularidad; instalar con dependencias obligatorias; detectar incompatibilidades;
activar/desactivar, quitar y actualizar; modpacks `.mrpack` que crean su propio perfil.

**Versiones**: Vanilla, Fabric, Quilt, Forge y NeoForge; perfiles con RAM y JVM; duplicar, exportar/importar, reparar,
eliminar; cliente, librerías y recursos con verificación SHA-1.

**Ajustes**: efectos, perfil de rendimiento (render y FPS), resolución, Java/JVM, Client ID de Azure, almacenamiento
(tamaños, limpiar caché, borrar versiones sin usar), registros (ver, compartir, borrar), actualizador y modo desarrollador.

**Ghost Premium**: solo apariencia (temas, marcos animados, insignias, efectos de fondo, skins decorativas). Nada esencial
queda bloqueado.

## Configurar el inicio de sesión Microsoft (una sola vez)

1. En https://portal.azure.com → *Microsoft Entra ID* → *Registros de aplicaciones* → *Nuevo registro*.
2. Tipos de cuenta: **cuentas personales de Microsoft** (o "cualquier directorio y cuentas personales").
3. En *Autenticación* activa **Permitir flujos de cliente público** (Sí).
4. Copia el **Id. de aplicación (cliente)** y pégalo en la pantalla de inicio de sesión o en Ajustes.
5. Mojang exige que las apps nuevas soliciten autorización para usar sus servicios:
   https://aka.ms/AppRegInfo. Mientras no la aprueben, el paso final da error 403 y la app lo explica.

## Premium

La compra todavía no existe: requiere Google Play Billing o un servidor de licencias. Para probar la interfaz, en
Ajustes → Acerca de toca 7 veces la versión (modo desarrollador) y aparecerá el interruptor de Premium local.

## Lo que todavía NO está (sin rodeos)

- **Minecraft aún no arranca.** JUGAR valida cuenta y archivos, combina los JSON de versión, expande los argumentos y guarda
  el comando completo (`instances/<perfil>/last-launch.txt`), pero falta el motor que ejecuta Java dentro de Android:
  un runtime ARM (8/17/21), las librerías nativas de LWJGL y la capa gráfica OpenGL. Es el siguiente gran paso y conviene
  hacerlo sobre componentes de código abierto de PojavLauncher respetando su licencia (LGPL-3.0).
- Forge y NeoForge: se descarga el instalador oficial; ejecutarlo necesita ese mismo runtime de Java.
- Premium sin cobro real (ver arriba). Los idiomas (traducciones) y las notificaciones no están hechos.
- Los data packs se guardan en la carpeta `datapacks` del perfil; hay que copiarlos a un mundo.
- Las descargas corren con la app abierta. El APK release va firmado con la llave de debug (sirve para instalar).

## Estructura

```
app/src/main/java/com/ghost/launcher/
  auth/       cuentas, Microsoft/Xbox/Minecraft, cifrado Keystore
  core/       ajustes, registros, actividad reciente
  launch/     preparación del lanzamiento (argumentos, classpath, options.txt)
  modrinth/   API, contenido por perfil, modpacks .mrpack
  premium/    cosméticos Premium
  skin/       visor 3D y biblioteca de skins
  theme/      temas y GlassCard
  ui/         pantallas (Inicio, Skins, Modrinth, Ajustes, Perfil, Login…) y efectos
  versions/   catálogo, perfiles, instalador
  downloads/  administrador de descargas
tools/gen_skins.py   genera las skins originales (PNG) de app/src/main/assets/skins
```
