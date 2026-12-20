package com.ghost.launcher.versions

enum class Loader(val label: String) {
    VANILLA("Vanilla"),
    FABRIC("Fabric"),
    QUILT("Quilt"),
    FORGE("Forge"),
    NEOFORGE("NeoForge")
}

enum class ProfileState { PENDING, INSTALLING, READY, WAITING_RUNTIME, FAILED }

data class McVersion(
    val id: String,
    val type: String,
    val url: String,
    val sha1: String?,
    val releaseTime: String
)

const val DEFAULT_JVM = "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions"

data class Profile(
    val id: String,
    val name: String,
    val mcVersion: String,
    val loader: Loader,
    val loaderVersion: String?,
    val ramMb: Int,
    val jvmArgs: String,
    val state: ProfileState = ProfileState.PENDING,
    val error: String? = null,
    /** Id de la versión que se lanzará (para Fabric/Quilt es el id del perfil del cargador). */
    val launchId: String = mcVersion
) {
    val summary: String
        get() = buildString {
            append(mcVersion)
            append(" · ")
            append(loader.label)
            if (loaderVersion != null) {
                append(' ')
                append(loaderVersion)
            }
        }
}
