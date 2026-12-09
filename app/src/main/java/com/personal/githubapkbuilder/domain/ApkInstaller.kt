package com.personal.githubapkbuilder.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object ApkInstaller {

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    suspend fun extractApkFromArtifactZip(context: Context, zipStream: InputStream): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val apkDir = File(context.cacheDir, "apks").apply { mkdirs() }
                ZipInputStream(zipStream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                            val outApk = File(apkDir, "build_${System.currentTimeMillis()}.apk")
                            FileOutputStream(outApk).use { fos ->
                                zis.copyTo(fos)
                            }
                            return@withContext Result.success(outApk)
                        }
                        entry = zis.nextEntry
                    }
                }
                Result.failure(IllegalStateException("El artefacto ZIP no contiene ningún archivo .apk"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun installApk(context: Context, apkFile: File): Result<Unit> {
        return try {
            if (!apkFile.exists()) {
                return Result.failure(IllegalArgumentException("El archivo APK no existe en disco"))
            }
            if (!canRequestPackageInstalls(context)) {
                openInstallPermissionSettings(context)
                return Result.failure(SecurityException("Autoriza 'Instalar apps desconocidas' y vuelve a pulsar Instalar"))
            }
            val authority = "${context.packageName}.provider"
            val apkUri = FileProvider.getUriForFile(context, authority, apkFile)

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
