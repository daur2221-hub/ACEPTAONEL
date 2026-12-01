package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DaySummaryEntity
import com.example.data.local.SettingsStore
import com.example.data.repository.ShiftRepository
import com.example.domain.model.OfferInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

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
