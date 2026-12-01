package com.example

import com.example.domain.engine.DecisionEngine
import com.example.domain.engine.OfferParseResult
import com.example.domain.engine.OfferParser
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferParserTest {

  private val parser = OfferParser()
  private val engine = DecisionEngine()

  @Test
  fun `parses verified DiDi offer layout with surge, breakdown, pickup and destination`() {
    val raw = """
      Moto
      $65.50
      1.2x
      $16.00 adicionales
      $3.02 de tarifa base dinámica
      9 min (3.1 km)
      Av. Insurgentes Sur 1234, Del Valle
      18 min (10.4 km)
      Calle Álvaro Obregón 85, Roma Norte
      Aceptar
    """.trimIndent()

    assertTrue(parser.isDiDiOfferVisible(raw))

    val result = parser.parse(raw)
    assertTrue(result is OfferParseResult.Success)
    val offer = (result as OfferParseResult.Success).offer
    assertEquals(65.50, offer.fareMxn, 0.01)
    assertEquals(1.2, offer.surgeMultiplier ?: 0.0, 0.01)
    assertEquals(16.00, offer.additionalMxn ?: 0.0, 0.01)
    assertEquals(3.02, offer.dynamicBaseMxn ?: 0.0, 0.01)
    assertEquals(9, offer.pickupMinutes)
    assertEquals(3.1, offer.pickupKm ?: 0.0, 0.01)
    assertEquals("Av. Insurgentes Sur 1234, Del Valle", offer.pickupAddress)
    assertEquals(18, offer.tripMinutes)
    assertEquals(10.4, offer.tripKm, 0.01)
    assertEquals("Calle Álvaro Obregón 85, Roma Norte", offer.destinationZone)
    assertFalse(offer.isRiskZone)
  }

  @Test
  fun `parses real DiDi video bottom card ignoring map earnings surge rating and detecting risk zone`() {
    val raw = """
      Rechazo permitido
      $239.81
      1.4X
      2.0X
      Moto
      88.60
      3.22 de tarifa base dinámica
      5.00 · 10 viajes
      6 min · 1.8 km
      Av. Gustavo Baz 102, Naucalpan
      28 min · 14.4 km
      Tlalnepantla de Baz, Estado de México
      Zona de riesgo
      Aceptar
    """.trimIndent()

    assertTrue(parser.isDiDiOfferVisible(raw))
    val result = parser.parse(raw)
    assertTrue(result is OfferParseResult.Success)
    val offer = (result as OfferParseResult.Success).offer

    // Must read standalone card fare 88.60, NOT top map earnings 239.81, 3.22, or 5.00 rating
    assertEquals(88.60, offer.fareMxn, 0.01)
    assertEquals(6, offer.pickupMinutes)
    assertEquals(1.8, offer.pickupKm ?: 0.0, 0.01)
    assertEquals(28, offer.tripMinutes)
    assertEquals(14.4, offer.tripKm, 0.01)
    assertTrue(offer.destinationZone?.contains("Tlalnepantla") == true)
    assertTrue(offer.isRiskZone)

    val decision = engine.evaluate(offer, RuleConfig(minPerKmEnabled = true, minPerKmMxn = 6.0, minHourlyEnabled = false, minFareEnabled = false))
    assertEquals(88.60 / 14.4, decision.effectivePerKmMxn ?: 0.0, 0.01)
    assertEquals(Verdict.NEL, decision.verdict)
    assertTrue(decision.reason.contains("Zona de riesgo"))
  }

  @Test
  fun `detects DiDi offer visibility only when offer card markers are present`() {
    assertFalse(parser.isDiDiOfferVisible("Buscando pedidos en tu zona\nConectado\n$239.81\n1.4X"))
    assertTrue(parser.isDiDiOfferVisible("Moto\nNuevo pedido\nAceptar"))
    assertTrue(parser.isDiDiOfferVisible("Chip Moto\n$45.00\n5 min (1.2 km)"))
  }

  @Test
  fun `partial offer missing secondary trip leg is NOT discarded`() {
    val missingTrip = """
      Moto
      $65.50
      9 min (3.1 km)
      Av. Insurgentes Sur 1234
      Aceptar
    """.trimIndent()
    val result = parser.parse(missingTrip)
    assertTrue(result is OfferParseResult.Success)
    val offer = (result as OfferParseResult.Success).offer
    assertEquals(65.50, offer.fareMxn, 0.01)
    assertEquals(9, offer.pickupMinutes)
    assertEquals(3.1, offer.pickupKm ?: 0.0, 0.01)
    assertEquals(0.0, offer.tripKm, 0.01)
  }

  @Test
  fun `fingerprint matches identical fare, pickup address and destination`() {
    val frame1 = parser.parse(
      """
      Moto
      $65.50
      9 min (3.1 km)
      Av. Insurgentes Sur 1234
      18 min (10.4 km)
      Calle Obregón 85
      Aceptar
      """.trimIndent()
    ) as OfferParseResult.Success

    val frame2 = parser.parse(
      """
      Moto
      $65.50
      9 min (3.1 km)
      av.  insurgentes sur 1234
      18 min (10.4 km)
      CALLE OBREGÓN 85
      Aceptar
      """.trimIndent()
    ) as OfferParseResult.Success

    assertEquals(
      parser.offerFingerprint(frame1.offer),
      parser.offerFingerprint(frame2.offer)
    )
  }
}
