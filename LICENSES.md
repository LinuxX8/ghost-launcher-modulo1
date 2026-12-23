# Licencias

## Código de Ghost Launcher (este repositorio)
Publicado como parte de una obra derivada de Amethyst-Android; las modificaciones se ofrecen bajo **LGPL-3.0**
para cumplir la licencia del motor. Cualquiera puede estudiarlas, modificarlas y redistribuirlas bajo esos términos.

## Motor de ejecución (no incluido en este repositorio)
El flujo de compilación descarga **Amethyst-Android** en una versión fija y le aplica `engine/apply_overlay.py`.
- Amethyst-Android: LGPL-3.0 (https://github.com/AngelAuraMC/Amethyst-Android). Deriva de PojavLauncher y Boardwalk.
- Componentes que incluye el motor (según su propia documentación): GL4ES (MIT), LWJGL3 (BSD-3), OpenJDK (GPLv2 con
  excepción Classpath), entre otros. Sus avisos completos están en la app, dentro de `assets/licenses`.
- Los runtimes de Java se descargan en el teléfono desde https://github.com/AngelAuraMC/angelauramc-openjdk-build.

## Bibliotecas de la interfaz
Jetpack Compose y AndroidX (Apache-2.0), OkHttp (Apache-2.0), Coil (Apache-2.0), Kotlin (Apache-2.0).

## Servicios externos
Spotify (API oficial; sujeto a sus términos y a que los controles requieren Premium).
Modrinth (API pública; los mods y modpacks tienen sus propias licencias), Mojang/Microsoft (versiones de Minecraft;
Minecraft es propiedad de Mojang/Microsoft y **no** se incluye en la app). Ghost Launcher no está afiliado a Mojang,
Microsoft, Modrinth ni Amethyst.

## Recursos propios
Las skins incluidas se generan con `tools/gen_skins.py` y son originales de este proyecto.
