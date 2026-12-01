package com.example.ota

import android.content.Context
import android.content.Intent

data class OtaUpdateInfo(
  val versionCode: Int,
  val versionName: String,
  val apkUrl: String
)

sealed interface OtaCheckResult {
  data class UpdateAvailable(val info: OtaUpdateInfo) : OtaCheckResult
  data object UpToDate : OtaCheckResult
  data class Error(val message: String) : OtaCheckResult
}

sealed interface OtaInstallResult {
  data object InstallerLaunched : OtaInstallResult
  data object NeedsInstallPermission : OtaInstallResult
  data class Error(val message: String) : OtaInstallResult
}

interface OtaUpdateManager {
  fun isSupported(): Boolean
  suspend fun checkForUpdate(updateUrl: String, currentVersionCode: Int): OtaCheckResult
  fun canInstallPackages(context: Context): Boolean
  fun createInstallPermissionIntent(context: Context): Intent?
  suspend fun downloadAndInstallApk(
    context: Context,
    apkUrl: String,
    onProgress: (Int?) -> Unit
  ): OtaInstallResult
}

object OtaChannelDefaults {
  const val TEST_CHANNEL_URL =
    "https://raw.githubusercontent.com/aceptaonel/releases/main/version-test.json"
  const val STABLE_CHANNEL_URL =
    "https://raw.githubusercontent.com/aceptaonel/releases/main/version.json"
  const val DEFAULT_OTA_URL = TEST_CHANNEL_URL

  fun channelLabelFromUrl(url: String): String {
    val lower = url.trim().lowercase()
    return if (
      lower.contains("test") ||
      lower.contains("prueba") ||
      lower.contains("beta") ||
      lower.contains("dev") ||
      lower.contains("staging")
    ) {
      "Canal prueba"
    } else {
      "Canal estable"
    }
  }
}
