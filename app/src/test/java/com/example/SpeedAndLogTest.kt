package com.example

import com.example.data.local.OfferEntity
import com.example.domain.engine.OfferLogFormatter
import com.example.domain.model.DriverDecision
import com.example.domain.model.RuleConfig
import com.example.domain.model.SpeedAndRuleCalculator
import com.example.ota.OtaChannelDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedAndLogTest {

  @Test
  fun `suggestMinPerKm returns null when measured speed is missing`() {
    assertNull(SpeedAndRuleCalculator.suggestMinPerKm(0.70, 88.0, null))
    assertNull(SpeedAndRuleCalculator.suggestMinPerKm(0.70, 88.0, 0.0))
  }

  @Test
  fun `suggestMinPerKm uses cost per km plus net per hour divided by measured speed rounded up`() {
    // 0.70 + (88.0 / 20.0) = 0.70 + 4.40 = 5.10 -> ceil = 6.0
    assertEquals(6.0, SpeedAndRuleCalculator.suggestMinPerKm(0.70, 88.0, 20.0)!!, 0.001)

    // 0.70 + (120.0 / 18.0) = 0.70 + 6.67 = 7.37 -> ceil = 8.0
    assertEquals(8.0, SpeedAndRuleCalculator.suggestMinPerKm(0.70, 120.0, 18.0)!!, 0.001)
  }

  @Test
  fun `formatPlainTextLog outputs readable Spanish changelog with rules and offer rows`() {
    val rules = RuleConfig(
      minPerKmEnabled = true,
      minPerKmMxn = 6.0,
      minHourlyEnabled = true,
      minHourlyMxn = 90.0,
      minFareEnabled = false
    )
    val offers = listOf(
      OfferEntity(
        id = 1L,
        dateIso = "2026-11-30",
        timestampMillis = 1764540000000L,
        fareMxn = 88.60,
        tripKm = 14.4,
        pickupMinutes = 6,
        pickupKm = 1.8,
        tripMinutes = 28,
        pickupAddress = "Naucalpan",
        destinationZone = "Tlalnepantla",
        isRiskZone = true,
        verdictName = "NEL",
        reason = "Zona de riesgo en destino",
        estimatedProfitMxn = 77.3,
        effectivePerKmMxn = 88.60 / 14.4,
        driverDecisionName = DriverDecision.REJECTED.name,
        sourceMethod = "OCR",
        appVersion = "0.6 (6)",
        rawText = ""
      ),
      OfferEntity(
        id = 2L,
        dateIso = "2026-12-01",
        timestampMillis = 1764540100000L,
        fareMxn = 45.0,
        tripKm = 0.0,
        pickupMinutes = 4,
        pickupKm = 1.0,
        tripMinutes = 15,
        pickupAddress = "Roma",
        destinationZone = "Condesa",
        isRiskZone = false,
        verdictName = "PENDIENTE",
        reason = "No se pudo leer la distancia del viaje",
        estimatedProfitMxn = null,
        effectivePerKmMxn = null,
        driverDecisionName = DriverDecision.PENDING.name,
        sourceMethod = "OCR",
        appVersion = "v0.6.1",
        rawText = ""
      ),
      OfferEntity(
        id = 3L,
        dateIso = "2026-12-02",
        timestampMillis = 1764540200000L,
        fareMxn = 39.36,
        tripKm = 4.2,
        pickupMinutes = 2,
        pickupKm = 0.278,
        tripMinutes = 12,
        pickupAddress = "Av. Central",
        destinationZone = "Rosarito 24, Ecatepec",
        isRiskZone = false,
        verdictName = "ACEPTA",
        reason = "Cumple todas las reglas",
        estimatedProfitMxn = 35.0,
        effectivePerKmMxn = 39.36 / 4.2,
        driverDecisionName = DriverDecision.ACCEPTED.name,
        sourceMethod = "OCR",
        appVersion = "v0.6.1",
        rawText = ""
      )
    )

    val text = OfferLogFormatter.formatPlainTextLog(offers, rules, "0.6.2", 8, dateLabel = "2026-12-04")
    assertTrue(text.contains("REGISTRO ACEPTA O NEL - v0.6.2 (cod. 8) | 2026-12-04"))
    assertTrue(text.contains("tarifa min Sin minimo"))
    assertTrue(text.contains("$88.60"))
    assertTrue(text.contains("viaje 14.4 km"))
    assertTrue(text.contains("[Zona de riesgo]"))
    assertTrue(text.contains("$6.2/km"))
    assertTrue(text.contains("NEL: Zona de riesgo en destino"))
    assertTrue(text.contains("gan s/d"))
    assertTrue(text.contains("PENDIENTE: No se pudo leer la distancia del viaje"))
    assertTrue(text.contains("rec 278 m/2 min"))
    assertFalse(text.contains("{"))
  }

  @Test
  fun `ota channel label and fixed URLs point to real daur2221-hub ACEPTAONEL repo`() {
    assertEquals(
      "https://raw.githubusercontent.com/daur2221-hub/ACEPTAONEL/main/version-test.json",
      OtaChannelDefaults.TEST_CHANNEL_URL
    )
    assertEquals(
      "https://raw.githubusercontent.com/daur2221-hub/ACEPTAONEL/main/version.json",
      OtaChannelDefaults.STABLE_CHANNEL_URL
    )
    assertEquals("Canal prueba", OtaChannelDefaults.channelLabelFromUrl(OtaChannelDefaults.TEST_CHANNEL_URL))
    assertEquals("Canal estable", OtaChannelDefaults.channelLabelFromUrl(OtaChannelDefaults.STABLE_CHANNEL_URL))
    assertEquals(
      OtaChannelDefaults.TEST_CHANNEL_URL,
      OtaChannelDefaults.resolveFixedUrl("https://raw.githubusercontent.com/aceptaonel/releases/main/version-test.json")
    )
    assertEquals(
      OtaChannelDefaults.STABLE_CHANNEL_URL,
      OtaChannelDefaults.resolveFixedUrl("https://raw.githubusercontent.com/aceptaonel/releases/main/version.json")
    )
  }
}
