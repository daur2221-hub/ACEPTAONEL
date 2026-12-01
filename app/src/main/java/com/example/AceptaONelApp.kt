package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.AppDatabase
import com.example.data.local.BillingPlaceholderManager
import com.example.data.local.SettingsStore
import com.example.data.repository.ShiftRepository
import com.example.service.OverlayStateHolder

class AppContainer(application: Application) {
  val database: AppDatabase by lazy { AppDatabase.getInstance(application) }
  val settingsStore: SettingsStore by lazy { SettingsStore(application) }
  val billingManager: BillingPlaceholderManager by lazy { BillingPlaceholderManager(settingsStore) }
  val repository: ShiftRepository by lazy {
    ShiftRepository(
      daySummaryDao = database.daySummaryDao(),
      offerDao = database.offerDao(),
      settingsStore = settingsStore
    )
  }
  val overlayStateHolder: OverlayStateHolder by lazy { OverlayStateHolder() }
  val otaManager: com.example.ota.OtaUpdateManager by lazy {
    com.example.ota.PlatformOtaUpdateManager()
  }
}

class AceptaONelApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    createNotificationChannel()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_SHIFT_CAPTURE,
        getString(R.string.notification_channel_shift_name),
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = getString(R.string.notification_channel_shift_desc)
      }
      val manager = getSystemService(NotificationManager::class.java)
      manager?.createNotificationChannel(channel)
    }
  }

  companion object {
    const val CHANNEL_SHIFT_CAPTURE = "shift_capture_channel"
  }
}
