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

enum class OtaChannel(val labelEs: String, val fixedUrl: String) {
  TEST(
    labelEs = "Canal prueba",
    fixedUrl = "https://raw.githubusercontent.com/daur2221-hub/ACEPTAONEL/main/version-test.json"
  ),
  STABLE(
    labelEs = "Canal estable",
    fixedUrl = "https://raw.githubusercontent.com/daur2221-hub/ACEPTAONEL/main/version.json"
  )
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
    "https://raw.githubusercontent.com/daur2221-hub/ACEPTAONEL/main/version-test.json"
  const val STABLE_CHANNEL_URL =
    "https://raw.githubusercontent.com/daur2221-hub/ACEPTAONEL/main/version.json"
  const val DEFAULT_OTA_URL = TEST_CHANNEL_URL

  fun channelFromUrl(url: String?): OtaChannel {
    val lower = url?.trim()?.lowercase().orEmpty()
    return if (lower == STABLE_CHANNEL_URL.lowercase() || lower.endsWith("/version.json")) {
      OtaChannel.STABLE
    } else {
      OtaChannel.TEST
    }
  }

  fun resolveFixedUrl(url: String?): String = channelFromUrl(url).fixedUrl

  fun channelLabelFromUrl(url: String?): String = channelFromUrl(url).labelEs
}
