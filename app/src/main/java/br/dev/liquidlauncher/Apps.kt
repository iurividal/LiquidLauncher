package br.dev.liquidlauncher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppInfo(val label: String, val packageName: String, val activity: String, val icon: ImageBitmap)

fun loadApps(context: Context): List<AppInfo> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            AppInfo(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName,
                activity = it.activityInfo.name,
                icon = it.loadIcon(pm).toBitmap(168, 168).asImageBitmap()
            )
        }
        .sortedBy { it.label.lowercase() }
}

/** Telefone, mensagens, navegador e câmera padrão do aparelho. */
fun dockApps(context: Context, apps: List<AppInfo>): List<AppInfo> {
    val intents = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    )
    val found = intents.mapNotNull { i ->
        val pkg = context.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName
        apps.firstOrNull { it.packageName == pkg }
    }.distinct()
    return (found + apps.filter { it !in found }).take(4)
}

fun Context.open(app: AppInfo) = runCatching {
    startActivity(
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(app.packageName, app.activity)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    )
}

fun Context.details(app: AppInfo) = runCatching {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
    )
}
