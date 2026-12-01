package com.example.data.local

import kotlinx.coroutines.delay

/**
 * Placeholder for Google Play Billing one-time IAP ("Quitar anuncios").
 * No real Play Billing product keys or network calls are included.
 */
class BillingPlaceholderManager(private val settingsStore: SettingsStore) {

  companion object {
    const val PRODUCT_ID_REMOVE_ADS = "quitar_anuncios_unico"
    const val DISPLAY_PRICE_MXN = "$49.00 MXN"
  }

  suspend fun purchaseRemoveAdsPlaceholder(): Result<Unit> {
    delay(350)
    settingsStore.setAdsRemoved(true)
    return Result.success(Unit)
  }

  suspend fun restorePurchasePlaceholder(): Result<Boolean> {
    delay(200)
    return Result.success(false)
  }
}
