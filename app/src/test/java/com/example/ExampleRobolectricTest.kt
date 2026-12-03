package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.pm.PackageInfoCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DaySummaryEntity
import com.example.data.local.SettingsStore
import com.example.data.repository.ShiftRepository
import com.example.domain.model.CaptureActivityState
import com.example.domain.model.DriverProfile
import com.example.domain.model.OfferInput
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import com.example.service.OverlayUiState
import com.example.ui.overlay.FloatingControlBubble
import com.example.ui.overlay.VerdictFrameOverlay
import com.example.ui.overlay.verdictColor
import com.example.ui.screens.AboutAndOtaSubsection
import com.example.ui.screens.SystemPermissionsState
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.AceptaONelTheme
import com.example.ui.theme.VerdictSinReglaColor
import com.example.ui.viewmodel.OtaUiState as ViewModelOtaUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `build config and package info report version 0_6 and code 6`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    assertEquals("0.6", BuildConfig.VERSION_NAME)
    assertEquals(6, BuildConfig.VERSION_CODE)
    assertEquals("0.6", info.versionName)
    assertEquals(6L, PackageInfoCompat.getLongVersionCode(info))
  }

  @Test
  fun `about screen shows version 0_6 beta cerrada code 6 and never exposes OTA URL`() {
    composeRule.setContent {
      AceptaONelTheme {
        AboutAndOtaSubsection(
          profile = DriverProfile(),
          otaState = ViewModelOtaUiState(),
          onSaveProfile = {},
          onCheckOtaUpdates = {},
          onStartOtaUpdate = {}
        )
      }
    }

    composeRule.onNodeWithText("Acepta o Nel").assertIsDisplayed()
    composeRule.onNodeWithText("Versión 0.6 · beta cerrada").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_about_version_code").assertIsDisplayed()
    composeRule.onNodeWithText("Código 6", substring = true).assertIsDisplayed()
    composeRule.onNodeWithText("Buscar actualización").assertIsDisplayed()

    assertEquals(0, composeRule.onAllNodesWithText("0.5", substring = true).fetchSemanticsNodes().size)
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
        dateIso = "2026-12-01",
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
      val loaded = db.daySummaryDao().observeDay("2026-12-01").first()
      assertEquals(820.0, loaded?.grossMxn ?: 0.0, 0.01)
      assertEquals(35.0, loaded?.realKmPerLiter ?: 0.0, 0.01)
      assertEquals(706.0, loaded?.netMxn ?: 0.0, 0.01)
    } finally {
      db.close()
    }
  }

  @Test
  fun `repository deduplicates re-reads and updates existing offer in place with 2-frame distance confirmation`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val settings = SettingsStore(context)
      settings.saveRuleConfig(
        RuleConfig(
          minPerKmEnabled = true,
          minPerKmMxn = 6.0,
          minHourlyEnabled = true,
          minHourlyMxn = 90.0,
          minFareEnabled = false
        )
      )
      val repo = ShiftRepository(
        daySummaryDao = db.daySummaryDao(),
        offerDao = db.offerDao(),
        settingsStore = settings
      )

      // Field log case 1: $70.10 initially misread as 0.2 km instead of 10.2 km
      val firstRead = OfferInput(
        fareMxn = 70.10,
        tripKm = 0.2,
        pickupMinutes = 6,
        pickupKm = 1.8,
        tripMinutes = 28,
        pickupAddress = "Av. Insurgentes Sur 500",
        destinationZone = "Calz. de Tlalpan 1200"
      )
      val (id1, res1) = repo.evaluateAndRecordOffer(firstRead, "OCR Pantalla")
      // Unconfirmed suspicious low distance stays PENDIENTE (NOT NEL!)
      assertEquals(Verdict.PENDIENTE, res1.verdict)

      // Frame 2 reads real 10.2 km -> updates SAME DB row to ACEPTA (~$124/h)
      val secondRead = firstRead.copy(tripKm = 10.2)
      val (id2, res2) = repo.evaluateAndRecordOffer(secondRead, "OCR Pantalla")
      assertEquals(id1, id2)
      assertEquals(Verdict.ACEPTA, res2.verdict)

      // Field log case 2: $73.90 initially misread as 1.6 km instead of 11.6 km
      val offer2Frame1 = OfferInput(
        fareMxn = 73.90,
        tripKm = 1.6,
        pickupMinutes = 6,
        pickupKm = 1.8,
        tripMinutes = 30,
        pickupAddress = "Eje Central 200",
        destinationZone = "Av. Universidad 900"
      )
      val (id3, res3) = repo.evaluateAndRecordOffer(offer2Frame1, "OCR Pantalla")
      assertEquals(Verdict.PENDIENTE, res3.verdict)

      val offer2Frame2 = offer2Frame1.copy(tripKm = 11.6)
      val (id4, res4) = repo.evaluateAndRecordOffer(offer2Frame2, "OCR Pantalla")
      assertEquals(id3, id4)
      assertEquals(Verdict.MAS_O_MENOS, res4.verdict)

      // Only 2 offer records in DB (1 per offer, zero duplicates)
      val storedOffers = db.offerDao().observeOffersForDay(repo.todayIso()).first()
      assertEquals(2, storedOffers.size)
      val updatedFirst = storedOffers.first { it.id == id1 }
      assertEquals(10.2, updatedFirst.tripKm, 0.01)
      assertEquals(Verdict.ACEPTA.name, updatedFirst.verdictName)
    } finally {
      db.close()
    }
  }

  @Test
  fun `floating bubble has no manual entry, shows status dot, and auto-collapses after 3 seconds`() {
    composeRule.setContent {
      AceptaONelTheme {
        FloatingControlBubble(
          state = OverlayUiState(
            isShiftActive = true,
            captureActivityState = CaptureActivityState.READING
          ),
          onDrag = { _, _ -> },
          onOpenApp = {},
          onToggleOverlay = {},
          onRestartCapture = {}
        )
      }
    }

    // Starts collapsed with only status dot, no manual entry button
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("overlay_bubble_collapsed").assertIsDisplayed()
    composeRule.onNodeWithTag("overlay_bubble_status_dot", useUnmergedTree = true).assertIsDisplayed()
    assertEquals(0, composeRule.onAllNodesWithTag("overlay_bubble_manual").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("Entrada manual", substring = true).fetchSemanticsNodes().size)

    // Tap expands controls (even while READING)
    composeRule.onNodeWithTag("overlay_bubble_collapsed").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("overlay_bubble_expanded").assertIsDisplayed()
    composeRule.onNodeWithTag("overlay_bubble_restart_capture").assertIsDisplayed()

    // Auto-collapses after ~3s without interaction
    composeRule.mainClock.advanceTimeBy(3500L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("overlay_bubble_collapsed").assertIsDisplayed()
  }

  @Test
  fun `verdict frame overlay uses sky blue for PENDIENTE and SIN_REGLA and always shows reason`() {
    assertEquals(VerdictSinReglaColor, verdictColor(Verdict.PENDIENTE))
    assertEquals(VerdictSinReglaColor, verdictColor(Verdict.SIN_REGLA))
    assertNotEquals(VerdictSinReglaColor, verdictColor(Verdict.ACEPTA))

    composeRule.setContent {
      AceptaONelTheme {
        VerdictFrameOverlay(
          state = OverlayUiState(
            isShiftActive = true,
            isOverlayFrameEnabled = true,
            isOfferOnScreen = true,
            currentVerdict = Verdict.PENDIENTE,
            verdictReason = "No se pudo leer la distancia del viaje",
            estimatedProfitMxn = null
          )
        )
      }
    }

    composeRule.onNodeWithTag("overlay_verdict_glow").assertIsDisplayed()
    composeRule.onNodeWithTag("overlay_verdict_pill").assertIsDisplayed()
    composeRule.onNodeWithText("PENDIENTE").assertIsDisplayed()
    composeRule.onNodeWithText("No se pudo leer la distancia del viaje").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithText("Gan.", substring = true).fetchSemanticsNodes().isEmpty())
  }

  @Test
  fun `today screen has no manual offer entry during shift`() {
    composeRule.setContent {
      AceptaONelTheme {
        TodayScreen(
          profile = DriverProfile(onboardingCompleted = true),
          rules = RuleConfig(),
          todaySummary = null,
          overlayState = OverlayUiState(),
          otaState = ViewModelOtaUiState(),
          rejectionStreak = 0,
          permissions = SystemPermissionsState(
            notificationsGranted = true,
            overlayGranted = true,
            batteryOptimizationIgnored = true,
            accessibilityEnabled = false
          ),
          onStartShift = {},
          onStopShift = {},
          onStartOtaUpdate = {},
          onDismissOtaBanner = {},
          onRequestNotifications = {},
          onRequestOverlay = {},
          onRequestBattery = {},
          onRequestAccessibility = {},
          onRecordDecision = { _, _ -> }
        )
      }
    }

    assertEquals(0, composeRule.onAllNodesWithTag("today_manual_offer_button").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("Evaluar viaje manual").fetchSemanticsNodes().size)
  }
}
