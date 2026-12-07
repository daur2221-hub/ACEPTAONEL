package com.example

import android.content.Context
import android.content.Intent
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
import com.example.data.local.OfferEntity
import com.example.data.local.SettingsStore
import com.example.data.repository.ShiftRepository
import com.example.domain.model.CaptureActivityState
import com.example.domain.model.DriverDecision
import com.example.domain.model.DriverProfile
import com.example.domain.model.OfferInput
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import com.example.ota.OtaCheckResult
import com.example.ota.OtaInstallResult
import com.example.ota.OtaUpdateInfo
import com.example.ota.OtaUpdateManager
import com.example.service.OverlayStateHolder
import com.example.service.OverlayUiState
import com.example.ui.overlay.FloatingControlBubble
import com.example.ui.overlay.VerdictFrameOverlay
import com.example.ui.overlay.verdictColor
import com.example.ui.screens.AboutAndOtaSubsection
import com.example.ui.screens.OffersScreen
import com.example.ui.screens.SystemPermissionsState
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.AceptaONelTheme
import com.example.ui.theme.VerdictSinReglaColor
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.OtaUiState as ViewModelOtaUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
  fun `build config and package info report version 0_6_2 and code 8`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    assertEquals("0.6.2", BuildConfig.VERSION_NAME)
    assertEquals(8, BuildConfig.VERSION_CODE)
    assertEquals("0.6.2", info.versionName)
    assertEquals(8L, PackageInfoCompat.getLongVersionCode(info))
  }

  @Test
  fun `about screen shows version 0_6_2 beta cerrada code 8 and never exposes OTA URL`() {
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
    composeRule.onNodeWithText("Versión 0.6.2 · beta cerrada").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_about_version_code").assertIsDisplayed()
    composeRule.onNodeWithText("Código 8", substring = true).assertIsDisplayed()
    composeRule.onNodeWithText("Buscar actualización").assertIsDisplayed()

    assertEquals(0, composeRule.onAllNodesWithText("Versión 0.6.1 · beta cerrada").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("Versión 0.6 · beta cerrada").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("0.5", substring = true).fetchSemanticsNodes().size)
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
  fun `dedup stress test folds garbled and swapped re-reads of $25_80 and $39_36 into exactly 2 DB records`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val settings = SettingsStore(context)
      val repo = ShiftRepository(
        daySummaryDao = db.daySummaryDao(),
        offerDao = db.offerDao(),
        settingsStore = settings
      )

      // $25.80 offer read twice with slightly different OCR addresses
      val a1 = OfferInput(
        fareMxn = 25.80,
        tripKm = 3.2,
        pickupMinutes = 4,
        pickupKm = 1.1,
        tripMinutes = 10,
        pickupAddress = "Av Central 50",
        destinationZone = "Calle Norte 12, Aragon"
      )
      val a2 = a1.copy(
        pickupAddress = "Av. Central 5O",
        destinationZone = "Calle Nte 12 Aragon"
      )
      val (idA1, _) = repo.evaluateAndRecordOffer(a1, "OCR Pantalla")
      val (idA2, _) = repo.evaluateAndRecordOffer(a2, "OCR Pantalla")
      assertEquals(idA1, idA2)

      // $39.36 offer read 6 times: partial (missed 278 m -> destination landed in pickupAddress),
      // garbled OCR, missing destination, and finally clean read
      val bFrames = listOf(
        OfferInput(
          fareMxn = 39.36,
          tripKm = 0.0,
          pickupMinutes = 12,
          pickupKm = 4.2,
          tripMinutes = null,
          pickupAddress = "Rosarito 24, Jardines de Sn Gabriel, Ecatepec",
          destinationZone = null
        ),
        OfferInput(
          fareMxn = 39.36,
          tripKm = 4.2,
          pickupMinutes = 2,
          pickupKm = 0.278,
          tripMinutes = 12,
          pickupAddress = "Av Central 100",
          destinationZone = "Rosario 24, Jardines San Gabriel"
        ),
        OfferInput(
          fareMxn = 39.36,
          tripKm = 4.2,
          pickupMinutes = 2,
          pickupKm = 0.278,
          tripMinutes = 12,
          pickupAddress = "",
          destinationZone = ""
        ),
        OfferInput(
          fareMxn = 39.36,
          tripKm = 4.2,
          pickupMinutes = 3,
          pickupKm = 0.278,
          tripMinutes = 12,
          pickupAddress = "Av. Central 100",
          destinationZone = "Rosarito 24, Ecatepec"
        ),
        OfferInput(
          fareMxn = 39.36,
          tripKm = 4.2,
          pickupMinutes = 2,
          pickupKm = 0.278,
          tripMinutes = 12,
          pickupAddress = "Av Central 100, Valle de Aragon",
          destinationZone = "Rosarito 24, Jardines de Sn Gabriel, Ecatepec"
        ),
        OfferInput(
          fareMxn = 39.36,
          tripKm = 4.2,
          pickupMinutes = 2,
          pickupKm = 0.278,
          tripMinutes = 12,
          pickupAddress = "Av. Central 100, Valle de Aragón",
          destinationZone = "Rosarito 24, Jardines de Sn Gabriel, Ecatepec"
        )
      )
      val bIds = bFrames.map { frame -> repo.evaluateAndRecordOffer(frame, "OCR Pantalla").first }
      assertEquals(1, bIds.distinct().size)

      val stored = db.offerDao().observeOffersForDay(repo.todayIso()).first()
      assertEquals(2, stored.size)
      val savedB = stored.first { it.id == bIds.first() }
      assertEquals(4.2, savedB.tripKm, 0.01)
      assertEquals(0.278, savedB.pickupKm ?: 0.0, 0.001)
      assertEquals(Verdict.ACEPTA.name, savedB.verdictName)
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

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("overlay_bubble_collapsed").assertIsDisplayed()
    composeRule.onNodeWithTag("overlay_bubble_status_dot", useUnmergedTree = true).assertIsDisplayed()
    assertEquals(0, composeRule.onAllNodesWithTag("overlay_bubble_manual").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("Entrada manual", substring = true).fetchSemanticsNodes().size)

    composeRule.onNodeWithTag("overlay_bubble_collapsed").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("overlay_bubble_expanded").assertIsDisplayed()
    composeRule.onNodeWithTag("overlay_bubble_restart_capture").assertIsDisplayed()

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
  fun `today screen shows closed beta disclaimer before starting capture and automatic OTA update banner`() {
    var startCalled = 0
    composeRule.setContent {
      AceptaONelTheme {
        TodayScreen(
          profile = DriverProfile(onboardingCompleted = true),
          rules = RuleConfig(),
          todaySummary = null,
          overlayState = OverlayUiState(),
          otaState = ViewModelOtaUiState(
            availableUpdate = OtaUpdateInfo(
              versionCode = 8,
              versionName = "0.6.2",
              apkUrl = "https://example.com/app.apk"
            )
          ),
          rejectionStreak = 0,
          permissions = SystemPermissionsState(
            notificationsGranted = true,
            overlayGranted = true,
            batteryOptimizationIgnored = true,
            accessibilityEnabled = false
          ),
          onStartShift = { startCalled++ },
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

    // Automatic OTA banner is visible on Hoy right away when an update exists
    if (BuildConfig.ENABLE_OTA_UPDATER) {
      composeRule.onNodeWithTag("today_ota_update_banner").assertIsDisplayed()
      composeRule.onNodeWithText("Nueva versión disponible").assertIsDisplayed()
      composeRule.onNodeWithText("Versión 0.6.2", substring = true).assertIsDisplayed()
      composeRule.onNodeWithTag("today_ota_update_button").assertIsDisplayed()
    }

    // Tapping Start Shift opens beta disclaimer first, does NOT start yet
    composeRule.onNodeWithTag("start_shift_button").performClick()
    composeRule.onNodeWithTag("shift_disclaimer_dialog").assertIsDisplayed()
    assertEquals(0, startCalled)

    // Cancel dismisses without starting
    composeRule.onNodeWithTag("shift_disclaimer_cancel_button").performClick()
    assertEquals(0, startCalled)
    assertEquals(0, composeRule.onAllNodesWithTag("shift_disclaimer_dialog").fetchSemanticsNodes().size)

    // Accept disclaimer starts capture
    composeRule.onNodeWithTag("start_shift_button").performClick()
    composeRule.onNodeWithTag("shift_disclaimer_accept_button").performClick()
    assertEquals(1, startCalled)
  }

  @Test
  fun `main viewmodel checks OTA automatically on app open and clears Hoy card when decision recorded`() = runTest {
    val app = ApplicationProvider.getApplicationContext<AceptaONelApp>()
    val originalOtaManager = app.container.otaManager
    try {
      app.container.otaManager = object : OtaUpdateManager {
        override fun isSupported(): Boolean = true
        override suspend fun checkForUpdate(updateUrl: String, currentVersionCode: Int): OtaCheckResult {
          return OtaCheckResult.UpdateAvailable(
            OtaUpdateInfo(
              versionCode = 99,
              versionName = "0.9.9",
              apkUrl = "https://example.com/update.apk"
            )
          )
        }
        override fun canInstallPackages(context: Context): Boolean = true
        override fun createInstallPermissionIntent(context: Context): Intent = Intent()
        override suspend fun downloadAndInstallApk(
          context: Context,
          apkUrl: String,
          onProgress: (Int?) -> Unit
        ): OtaInstallResult = OtaInstallResult.InstallerLaunched
      }

      val vm = MainViewModel(app)
      vm.checkForUpdatesOnAppOpen(force = true)

      val deadline = System.currentTimeMillis() + 3000L
      while (System.currentTimeMillis() < deadline && vm.otaState.value.availableUpdate == null) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(20)
      }
      if (BuildConfig.ENABLE_OTA_UPDATER) {
        assertEquals("0.9.9", vm.otaState.value.availableUpdate?.versionName)
      }

      // Seed an evaluated offer and mark Accepted -> updates DaySummary & clears Hoy card idempotently
      val repo = app.container.repository
      val dayBefore = app.container.database.daySummaryDao().getDay(repo.todayIso())
      val beforeTrips = dayBefore?.tripsCount ?: 0
      val beforeGross = dayBefore?.grossMxn ?: 0.0

      val offer = OfferInput(
        fareMxn = 55.0,
        tripKm = 5.0,
        pickupMinutes = 3,
        pickupKm = 1.0,
        tripMinutes = 12,
        pickupAddress = "Inicio",
        destinationZone = "Fin"
      )
      val (offerId, res) = repo.evaluateAndRecordOffer(offer, "OCR Pantalla")
      app.container.overlayStateHolder.updateOfferVerdict(
        offerId = offerId,
        offer = offer,
        result = res,
        fingerprint = repo.offerFingerprint(offer),
        source = "OCR Pantalla",
        streak = 0,
        maxStreak = 2,
        streakEnabled = false
      )

      assertTrue(repo.recordDriverDecision(offerId, DriverDecision.ACCEPTED))
      // Repeating same decision returns false (no +2 double count!)
      assertFalse(repo.recordDriverDecision(offerId, DriverDecision.ACCEPTED))

      val dayAfter = app.container.database.daySummaryDao().getDay(repo.todayIso())
      assertEquals(beforeTrips + 1, dayAfter?.tripsCount)
      assertEquals(beforeGross + 55.0, dayAfter?.grossMxn ?: 0.0, 0.01)

      app.container.overlayStateHolder.clearLastEvaluatedOffer()
      assertNull(app.container.overlayStateHolder.state.value.lastOffer)
      assertNull(app.container.overlayStateHolder.state.value.lastOfferId)
    } finally {
      app.container.otaManager = originalOtaManager
    }
  }

  @Test
  fun `multi-day history persists across days and OffersScreen day selector switches dates`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      db.offerDao().insertOffer(
        OfferEntity(
          dateIso = "2026-12-01",
          timestampMillis = 1764540000000L,
          fareMxn = 42.0,
          tripKm = 5.0,
          pickupMinutes = 4,
          pickupKm = 1.0,
          tripMinutes = 12,
          pickupAddress = "Ayer Origen",
          destinationZone = "Ayer Destino",
          isRiskZone = false,
          verdictName = Verdict.ACEPTA.name,
          reason = "OK",
          estimatedProfitMxn = 37.8,
          effectivePerKmMxn = 8.4,
          driverDecisionName = DriverDecision.ACCEPTED.name,
          sourceMethod = "OCR Pantalla",
          appVersion = "v0.6.1",
          rawText = ""
        )
      )
      db.offerDao().insertOffer(
        OfferEntity(
          dateIso = "2026-12-02",
          timestampMillis = 1764626400000L,
          fareMxn = 60.0,
          tripKm = 7.0,
          pickupMinutes = 5,
          pickupKm = 1.2,
          tripMinutes = 18,
          pickupAddress = "Hoy Origen",
          destinationZone = "Hoy Destino",
          isRiskZone = false,
          verdictName = Verdict.ACEPTA.name,
          reason = "OK",
          estimatedProfitMxn = 54.0,
          effectivePerKmMxn = 8.57,
          driverDecisionName = DriverDecision.PENDING.name,
          sourceMethod = "OCR Pantalla",
          appVersion = "v0.6.1",
          rawText = ""
        )
      )

      val dates = db.offerDao().observeOfferDates().first()
      assertEquals(listOf("2026-12-02", "2026-12-01"), dates)

      val yesterdayOffers = db.offerDao().observeOffersForDay("2026-12-01").first()
      assertEquals(1, yesterdayOffers.size)
      assertEquals(42.0, yesterdayOffers.first().fareMxn, 0.01)

      var selectedDate = "2026-12-02"
      composeRule.setContent {
        AceptaONelTheme {
          OffersScreen(
            offers = yesterdayOffers,
            rejectionStreak = 0,
            rules = RuleConfig(),
            selectedDateIso = "2026-12-01",
            availableDates = listOf("2026-12-02", "2026-12-01"),
            todayIso = "2026-12-02",
            onSelectDate = { selectedDate = it },
            onRecordDecision = { _, _ -> },
            onCopyLog = {}
          )
        }
      }

      composeRule.onNodeWithTag("offers_day_selector").assertIsDisplayed()
      composeRule.onNodeWithTag("offers_day_chip_2026-12-01").assertIsDisplayed()
      composeRule.onNodeWithText("Ofertas (Ayer): 1").assertIsDisplayed()
      composeRule.onNodeWithTag("offers_day_chip_2026-12-02").performClick()
      assertEquals("2026-12-02", selectedDate)
    } finally {
      db.close()
    }
  }

  @Test
  fun `active trip offer shows bubble-only verdict without frame overlay and dismiss never stops capture`() {
    var dismissCalled = 0
    val activeTripOfferState = OverlayUiState(
      isShiftActive = true,
      isOverlayFrameEnabled = true,
      isOfferOnScreen = true,
      isOnActiveTrip = true,
      captureActivityState = CaptureActivityState.READING,
      currentVerdict = Verdict.ACEPTA,
      verdictReason = "Cumple tus reglas",
      estimatedProfitMxn = 42.0
    )

    composeRule.setContent {
      AceptaONelTheme {
        VerdictFrameOverlay(state = activeTripOfferState)
        FloatingControlBubble(
          state = activeTripOfferState,
          onDrag = { _, _ -> },
          onOpenApp = {},
          onToggleOverlay = {},
          onRestartCapture = {},
          onDismissVerdict = { dismissCalled++ }
        )
      }
    }

    // Frame glow/banner is suppressed during an active trip so DiDi bottom bar is never covered
    assertEquals(0, composeRule.onAllNodesWithTag("overlay_verdict_glow").fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithTag("overlay_verdict_pill").fetchSemanticsNodes().size)

    // Compact bubble-only verdict chip is shown and dismisses cleanly
    composeRule.onNodeWithTag("overlay_bubble_verdict_chip").assertIsDisplayed()
    composeRule.onNodeWithText("ACEPTA").assertIsDisplayed()
    composeRule.onNodeWithTag("overlay_bubble_dismiss_verdict").performClick()
    assertEquals(1, dismissCalled)

    // Verify OverlayStateHolder state machine: dismiss keeps shift & capture alive and suppresses re-show
    val holder = OverlayStateHolder()
    holder.setShiftStarted(com.example.domain.model.CaptureMethod.AUTOMATIC, "En espera")
    val sampleOffer = OfferInput(
      fareMxn = 48.50,
      tripKm = 6.8,
      pickupMinutes = 3,
      pickupKm = 0.8,
      tripMinutes = 14,
      pickupAddress = "Reforma 100",
      destinationZone = "Durango 45"
    )
    val sampleDecision = com.example.domain.model.DecisionResult(
      verdict = Verdict.ACEPTA,
      reason = "Cumple tus reglas",
      estimatedProfitMxn = 42.0,
      effectivePerKmMxn = 7.13,
      effectiveHourlyMxn = 148.0,
      evaluatedRules = emptyList()
    )
    holder.updateOfferVerdict(
      offerId = 10L,
      offer = sampleOffer,
      result = sampleDecision,
      fingerprint = "48.50|reforma 100|durango 45|false",
      source = "OCR Pantalla",
      streak = 0,
      maxStreak = 2,
      streakEnabled = false,
      isOnActiveTrip = true
    )
    assertTrue(holder.state.value.isOfferOnScreen)
    assertTrue(holder.state.value.isOnActiveTrip)

    holder.dismissVerdictOverlay()
    assertFalse(holder.state.value.isOfferOnScreen)
    assertTrue(holder.state.value.isShiftActive)
    assertEquals(CaptureActivityState.IDLE, holder.state.value.captureActivityState)
    assertEquals("48.50|reforma 100|durango 45|false", holder.state.value.dismissedFingerprint)

    // Same offer frame still on screen remains dismissed
    holder.updateOfferVerdict(
      offerId = 10L,
      offer = sampleOffer,
      result = sampleDecision,
      fingerprint = "48.50|reforma 100|durango 45|false",
      source = "OCR Pantalla",
      streak = 0,
      maxStreak = 2,
      streakEnabled = false,
      isOnActiveTrip = true
    )
    assertFalse(holder.state.value.isOfferOnScreen)

    // Once offer leaves screen, idle clears dismissedFingerprint so a new offer can show later
    holder.setCaptureIdle(isOnActiveTrip = true)
    assertFalse(holder.state.value.isOfferOnScreen)
    assertNull(holder.state.value.dismissedFingerprint)
    assertTrue(holder.state.value.isOnActiveTrip)
  }
}
