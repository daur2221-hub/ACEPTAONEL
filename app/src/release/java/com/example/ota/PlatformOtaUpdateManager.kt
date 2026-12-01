package com.example.ota

import android.content.Context
import android.content.Intent

/**
 * Play Store (release) stub: self-updating and REQUEST_INSTALL_PACKAGES are compiled out.
 */
class PlatformOtaUpdateManager : OtaUpdateManager {
  override fun isSupported(): Boolean = false

  override suspend fun checkForUpdate(updateUrl: String, currentVersionCode: Int): OtaCheckResult =
    OtaCheckResult.UpToDate

  override fun canInstallPackages(context: Context): Boolean = false

  override fun createInstallPermissionIntent(context: Context): Intent? = null

  override suspend fun downloadAndInstallApk(
    context: Context,
    apkUrl: String,
    onProgress: (Int?) -> Unit
  ): OtaInstallResult = OtaInstallResult.Error("Actualizaciones gestionadas por Google Play")
}
