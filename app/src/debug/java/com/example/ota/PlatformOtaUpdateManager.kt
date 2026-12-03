package com.example.ota

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sideloaded-only OTA updater implementation (compiled only in debug builds).
 */
class PlatformOtaUpdateManager : OtaUpdateManager {

  override fun isSupported(): Boolean = true

  override suspend fun checkForUpdate(
    updateUrl: String,
    currentVersionCode: Int
  ): OtaCheckResult = withContext(Dispatchers.IO) {
    val trimmedUrl = updateUrl.trim()
    if (trimmedUrl.isEmpty() ||
      (!trimmedUrl.startsWith("https://", ignoreCase = true) &&
        !trimmedUrl.startsWith("http://", ignoreCase = true))
    ) {
      return@withContext OtaCheckResult.Error("URL de actualización inválida")
    }

    runCatching {
      val connection = (URL(trimmedUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        useCaches = false
        defaultUseCaches = false
        connectTimeout = 8_000
        readTimeout = 8_000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
        setRequestProperty("Pragma", "no-cache")
        setRequestProperty("User-Agent", "AceptaONel-Android")
      }
      try {
        val code = connection.responseCode
        if (code !in 200..299) {
          return@withContext OtaCheckResult.Error("Error del servidor ($code)")
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val remoteCode = json.optInt("versionCode", 0)
        val remoteName = json.optString("versionName", "").trim()
        val apkUrl = json.optString("apkUrl", "").trim()

        if (remoteCode <= 0 || remoteName.isEmpty() || apkUrl.isEmpty()) {
          return@withContext OtaCheckResult.Error("Archivo de versión incompleto")
        }

        if (remoteCode > currentVersionCode) {
          OtaCheckResult.UpdateAvailable(
            OtaUpdateInfo(
              versionCode = remoteCode,
              versionName = remoteName,
              apkUrl = apkUrl
            )
          )
        } else {
          OtaCheckResult.UpToDate
        }
      } finally {
        connection.disconnect()
      }
    }.getOrElse {
      OtaCheckResult.Error("No se pudo consultar actualización. Revisa tu conexión.")
    }
  }

  override fun canInstallPackages(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      context.packageManager.canRequestPackageInstalls()
    } else {
      true
    }
  }

  override fun createInstallPermissionIntent(context: Context): Intent? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}")
      )
    } else {
      null
    }
  }

  override suspend fun downloadAndInstallApk(
    context: Context,
    apkUrl: String,
    onProgress: (Int?) -> Unit
  ): OtaInstallResult = withContext(Dispatchers.IO) {
    if (!canInstallPackages(context)) {
      return@withContext OtaInstallResult.NeedsInstallPermission
    }

    val trimmedApkUrl = apkUrl.trim()
    if (!trimmedApkUrl.startsWith("https://", ignoreCase = true) &&
      !trimmedApkUrl.startsWith("http://", ignoreCase = true)
    ) {
      return@withContext OtaInstallResult.Error("URL de APK inválida")
    }

    runCatching {
      val otaDir = File(context.cacheDir, "ota").apply { mkdirs() }
      val apkFile = File(otaDir, "acepta-o-nel-update.apk")
      if (apkFile.exists()) apkFile.delete()

      val connection = (URL(trimmedApkUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
      }
      try {
        val code = connection.responseCode
        if (code !in 200..299) {
          return@withContext OtaInstallResult.Error("No se pudo descargar APK ($code)")
        }
        val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
        var downloaded = 0L
        val buffer = ByteArray(16 * 1024)
        connection.inputStream.use { input ->
          FileOutputStream(apkFile).use { output ->
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              output.write(buffer, 0, read)
              downloaded += read
              val pct = totalBytes?.let { ((downloaded * 100L) / it).toInt().coerceIn(0, 100) }
              onProgress(pct)
            }
          }
        }
      } finally {
        connection.disconnect()
      }

      val contentUri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.ota.fileprovider",
        apkFile
      )
      val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      withContext(Dispatchers.Main) {
        context.startActivity(installIntent)
      }
      OtaInstallResult.InstallerLaunched
    }.getOrElse { err ->
      OtaInstallResult.Error(err.localizedMessage ?: "Error al descargar o abrir instalador")
    }
  }
}
