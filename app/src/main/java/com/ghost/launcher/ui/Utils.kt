package com.ghost.launcher.ui

import android.content.Context
import java.io.File

fun fmtBytes(b: Long): String = when {
    b < 0 -> "?"
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "%.1f KB".format(b / 1024.0)
    b < 1024L * 1024 * 1024 -> "%.1f MB".format(b / 1048576.0)
    else -> "%.2f GB".format(b / 1073741824.0)
}

fun fmtEta(s: Long): String = if (s < 0) "—" else "%d:%02d".format(s / 60, s % 60)

fun appVersion(ctx: Context): String =
    try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

fun folderSize(dir: File): Long =
    dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
