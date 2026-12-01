package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.core.content.pm.PackageInfoCompat
import com.example.data.local.AppDatabase
import com.example.data.local.DaySummaryEntity
import com.example.data.local.SettingsStore
import com.example.data.repository.ShiftRepository
import com.example.domain.model.DriverProfile
import com.example.domain.model.OfferInput
import com.example.ui.screens.AboutAndOtaSubsection
import com.example.ui.theme.AceptaONelTheme
import com.example.ui.viewmodel.OtaUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `build config and package info report version 0_5 and code 5`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    assertEquals("0.5", BuildConfig.VERSION_NAME)
    assertEquals(5, BuildConfig.VERSION_CODE)
    assertEquals("0.5", info.versionName)
    assertEquals(5L, PackageInfoCompat.getLongVersionCode(info))
  }

  @Test
  fun `about screen shows version 0_5 beta cerrada code 5 and never exposes OTA URL`() {
    composeRule.setContent {
      AceptaONelTheme {
        AboutAndOtaSubsection(
          profile = DriverProfile(),
          otaState = OtaUiState(),
          onSaveProfile = {},
          onCheckOtaUpdates = {},
          onStartOtaUpdate = {}
        )
      }
    }

    composeRule.onNodeWithText("Acepta o Nel").assertIsDisplayed()
    composeRule.onNodeWithText("Versión 0.5 · beta cerrada").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_about_version_code").assertIsDisplayed()
    composeRule.onNodeWithText("Código 5", substring = true).assertIsDisplayed()
    composeRule.onNodeWithText("Buscar actualización").assertIsDisplayed()

    assertEquals(0, composeRule.onAllNodesWithText("0.3", substring = true).fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("0.4", substring = true).fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("github", substring = true).fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("https://", substring = true).fetchSemanticsNodes().size)
  }

  @Test
  fun `read Spanish app name from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Acepta o Nel", appName)
  }

  @Test
  fun `room database persists day summary metrics`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val day = DaySummaryEntity(
        dateIso = "2026-11-30",
        grossMxn = 820.0,
        cashMxn = 350.0,
        cardMxn = 470.0,
        taxesMxn = 65.0,
        tripsCount = 14,
        durationMinutes = 300,
        realKm = 70.0,
        gasSpentMxn = 49.0,
        gasLitersUsed = 2.0
      )
      db.daySummaryDao().upsertDay(day)
      val loaded = db.daySummaryDao().observeDay("2026-11-30").first()
      assertEquals(820.0, loaded?.grossMxn ?: 0.0, 0.01)
      assertEquals(35.0, loaded?.realKmPerLiter ?: 0.0, 0.01)
      assertEquals(706.0, loaded?.netMxn ?: 0.0, 0.01)
    } finally {
      db.close()
    }
  }

  @Test
  fun `repository deduplicates frames with same fare, pickup address and destination`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val repo = ShiftRepository(
        daySummaryDao = db.daySummaryDao(),
        offerDao = db.offerDao(),
        settingsStore = SettingsStore(context)
      )
      val offer = OfferInput(
        fareMxn = 65.50,
        tripKm = 10.4,
        pickupMinutes = 9,
        pickupKm = 3.1,
        tripMinutes = 18,
        pickupAddress = "Av. Insurgentes Sur 1234",
        destinationZone = "Calle Álvaro Obregón 85"
      )
      val (id1, _) = repo.evaluateAndRecordOffer(offer, "OCR Pantalla")
      val (id2, _) = repo.evaluateAndRecordOffer(
        offer.copy(pickupAddress = "av. insurgentes sur 1234"),
        "OCR Pantalla"
      )
      assertEquals(id1, id2)
      val storedOffers = db.offerDao().observeOffersForDay(repo.todayIso()).first()
      assertEquals(1, storedOffers.size)
    } finally {
      db.close()
    }
  }
}
