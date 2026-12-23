# Ghost Launcher (Android)

**v0.4.0 — primera integración con un motor real.** Ghost ahora se compila de dos formas:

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

## Estado real

Hecho (escrito, sin probar en teléfono): rediseño, personaje 3D, skins, cuentas, Modrinth, perfiles, ajustes, puente al motor.
Pendiente: Ghost Store y Coins, misiones, Ghost Client, multijugador, Spotify, controles propios, gestor de archivos, web.
Los ajustes de renderizador y controles del motor se abren desde **Ajustes → Pantallas clásicas del motor**.
El APK release con motor no se genera: Amethyst firma el release con una llave privada que no tenemos.

Las licencias están en `LICENSES.md`.
