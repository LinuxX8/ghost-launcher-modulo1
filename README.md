# Ghost Launcher (Android)

**v0.5.0.** Ghost se compila de dos formas:

| Archivo | Qué es |
|---|---|
| `GhostLauncher-debug.apk` | Ghost + motor de Amethyst: **intenta ejecutar Minecraft de verdad** |
| `GhostLauncher-UI-debug.apk` | Solo la interfaz (para probar diseño; no ejecuta el juego) |

> Nada de esto se ha compilado ni probado todavía en un teléfono. Es el primer intento: lo esperable es que el flujo de
> GitHub marque algún error que habrá que corregir. Pásame el error del paso en rojo y lo arreglo.

## Cómo obtener los APK

1. Usa el repositorio público `LinuxX8/ghost-launcher-modulo1`, que ya contiene todo el contenido de esta carpeta (incluida `.github`).
2. Pestaña **Actions** → **Build Ghost Launcher** (corre solo al subir; también con *Run workflow*). Tarda 20–40 min el primer
   intento porque compila el motor (C y Java).
3. Descarga los artefactos: **GhostLauncher-APK** (con motor) y **GhostUI-APK** (solo interfaz).

## Cómo funciona

```
tu repo (ghostui/ app/ engine/)          Amethyst-Android (versión fija, LGPLv3)
        │                                              │
  job "ui": compila la interfaz  ──► ghostui-release.aar
                                                       │
  job "engine": descarga Amethyst + aplica engine/apply_overlay.py + añade el .aar ──► GhostLauncher-debug.apk
```

- `ghostui/` — toda la interfaz (Kotlin + Compose): Inicio, Skins 3D, Modrinth, Ajustes, cuentas…
- `app/` — app independiente que solo muestra la interfaz.
- `engine/GhostEngineBridge.java` — puente: traduce JUGAR a las estructuras de Amethyst (cuenta, perfil, RAM, arranque).
- `engine/apply_overlay.py` — parches mínimos a Amethyst (monta la interfaz Ghost, cambia nombre e id de la app). Si
  Amethyst cambia y un parche no encaja, el flujo falla con un mensaje claro en vez de generar un APK incompleto.

Al pulsar **JUGAR**: Ghost renueva la sesión Microsoft, guarda la cuenta y el perfil en el formato del motor y el motor
descarga lo que falte (runtime de Java, librerías, recursos) y arranca el juego. Mientras tanto, el progreso real del motor
se ve en Inicio.

## Primera prueba recomendada

1. Instala `GhostLauncher-debug.apk`, abre y toca **Explorar sin iniciar sesión** o inicia sesión (ver más abajo).
2. **Versiones** → *Nuevo perfil* → Releases → **1.8.9** o **1.12.2** (Java 8), cargador Vanilla → *Crear e instalar*.
3. **Inicio** → **JUGAR**. La primera vez el motor descarga el runtime de Java 8.
4. Si falla: **Ajustes → Registros → Compartir** y mándame el texto; el motor además guarda sus propios registros.

Para versiones nuevas (1.17+) el motor descarga Java 17 o 21 al primer uso. Forge y NeoForge **no** se lanzan todavía desde Ghost.

## Cuenta Microsoft

Necesita un Client ID de tu propia app de Azure (flujo por código de dispositivo):
1. https://portal.azure.com → *Microsoft Entra ID* → *Registros de aplicaciones* → *Nuevo registro* (cuentas personales).
2. *Autenticación* → permitir flujos de cliente público.
3. Pega el *Id. de aplicación (cliente)* en la pantalla de inicio de sesión.
4. Mojang exige autorizar apps nuevas: https://aka.ms/AppRegInfo. Hasta que lo aprueben, el último paso da error 403.

Ghost nunca ve tu contraseña. Sin cuenta, el modo invitado explora el launcher pero **no** permite jugar.

## Novedades de la v0.5.0

- **Perfil local (sin Microsoft)**: crea un nombre propio (3 a 16 caracteres) y juega en modo un jugador o en servidores que
  admiten modo sin conexión. No es una cuenta Microsoft, no tiene token ni skin sincronizada, no entra a servidores con
  autenticación oficial y no verifica que tengas Minecraft (es un producto de pago de Mojang). Se explica antes del primer uso.
- **Ghost Store y Ghost Coins (todo gratis)**: monedas ganadas con la recompensa diaria (con racha) y misiones reales
  (crear perfil, instalar versión o mod, añadir servidor, cambiar tema, importar skin…). Se canjean por marcos, insignias,
  fondos, temas, skins decorativas y títulos, con vista previa, confirmación, inventario, favoritos e historial.
  Las monedas se guardan cifradas **solo en el dispositivo**; sin servidor no son a prueba de manipulación.
  Los cosméticos son de Ghost Launcher: no se ven en servidores. No hay pagos ni anuncios.
- **Multijugador**: lista propia de servidores (nombre, dirección, favoritos, recientes), estado real por consulta directa
  (jugadores, versión, latencia, icono) y "Añadir al juego" (escribe `servers.dat` del perfil **conservando** los servidores
  que ya tuvieras y guardando copia `servers.dat.bak`). No resuelve registros SRV.
- **Ghost Client**: conjunto curado de mods reales de Modrinth (Sodium, Lithium, FerriteCore, Entity Culling, Dynamic FPS,
  AppleSkin, Xaero's Minimap, Mod Menu, Zoomify, Iris) con paquetes Ligero/Equilibrado/Completo. La compatibilidad se
  consulta en Modrinth para la versión y el cargador del perfil; nada se inventa. Sodium e Iris pueden no funcionar con los
  renderizadores de Android. No incluye trampas.
- **Spotify**: OAuth oficial con PKCE (sin contraseñas ni secretos). Crea una app en developer.spotify.com, añade la Redirect URI
  `ghostlauncher://spotify` y pega el Client ID en Ajustes → Spotify. Widget en Inicio con canción, portada y progreso;
  los controles solo funcionan con Spotify Premium (regla de Spotify).
- **Archivos**: gestor limitado a la carpeta del juego (copiar, mover, renombrar, eliminar con confirmación, importar,
  exportar, ZIP de carpetas, buscar y ordenar). Sin permisos especiales.
- **Web** (`web/`): sitio estático listo para Netlify. El botón de descarga dice "En desarrollo" hasta que pongas un APK real.

## Estado real

Todo está escrito pero **nada se ha probado en un teléfono** (ni compilado de verdad). Sin resultados de pruebas no se
afirma compatibilidad con ningún dispositivo.

Pendiente o no hecho:
- Que Minecraft arranque (primer intento con el motor de Amethyst, sin verificar). Forge/NeoForge no se lanzan.
- Controles táctiles propios (se usan los del motor), reproductor de música local, importar listas de servidores,
  noticias de Discord/guías/FAQ dentro de la app, idiomas y notificaciones.
- Cosméticos de tarjetas/decoraciones de Home; moneda validada por servidor.
- Probar y documentar dispositivos, Android y versiones de Minecraft.
- APK release con motor (Amethyst firma con una llave privada que no tenemos).

Las licencias están en `LICENSES.md`.
