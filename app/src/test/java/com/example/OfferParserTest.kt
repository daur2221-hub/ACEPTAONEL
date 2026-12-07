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

  @Test
  fun `parses two-digit trip km across split lines, OCR I or l or pipe confusion, and standalone leg-2 km`() {
    // 1) Split line between min and (10.2 km)
    val splitLine = """
      Moto
      $70.10
      6 min · 1.8 km
      Av. Insurgentes Sur 500
      28 min
      (10.2 km)
      Calz. de Tlalpan 1200
      Aceptar
    """.trimIndent()
    val res1 = parser.parse(splitLine) as OfferParseResult.Success
    assertEquals(28, res1.offer.tripMinutes)
    assertEquals(10.2, res1.offer.tripKm, 0.01)

    // 2) OCR reads leading '1' as '|', 'l', or with space: "|0.2 km", "l1.6 km", "1 0.2 km"
    val pipeConfused = parser.parse(
      """
      Moto
      $70.10
      6 min · 1.8 km
      Av. Insurgentes Sur 500
      28 min · |0.2 km
      Calz. de Tlalpan 1200
      Aceptar
      """.trimIndent()
    ) as OfferParseResult.Success
    assertEquals(10.2, pipeConfused.offer.tripKm, 0.01)

    val lowercaseLConfused = parser.parse(
      """
      Moto
      $73.90
      6 min · 1.8 km
      Av. Insurgentes Sur 500
      30 min (l1.6 km)
      Calz. de Tlalpan 1200
      Aceptar
      """.trimIndent()
    ) as OfferParseResult.Success
    assertEquals(11.6, lowercaseLConfused.offer.tripKm, 0.01)

    val spacedOne = parser.parse(
      """
      Moto
      $70.10
      6 min · 1.8 km
      Av. Insurgentes Sur 500
      28 min · 1 0.2 km
      Calz. de Tlalpan 1200
      Aceptar
      """.trimIndent()
    ) as OfferParseResult.Success
    assertEquals(10.2, spacedOne.offer.tripKm, 0.01)

    // 3) Missing "min" label on leg 2 still rescues standalone 10.2 km
    val missingMinOnLeg2 = parser.parse(
      """
      Moto
      $70.10
      6 min · 1.8 km
      Av. Insurgentes Sur 500
      10.2 km
      Calz. de Tlalpan 1200
      Aceptar
      """.trimIndent()
    ) as OfferParseResult.Success
    assertEquals(10.2, missingMinOnLeg2.offer.tripKm, 0.01)

    // 4) Fingerprint excludes tripKm so 0.2 km -> 10.2 km resolves as same offer
    val badFirstRead = pipeConfused.offer.copy(tripKm = 0.2)
    assertEquals(
      parser.offerFingerprint(badFirstRead),
      parser.offerFingerprint(pipeConfused.offer)
    )
  }

  @Test
  fun `parses meter pickup 278 m as pickupKm 0_278 and keeps 4_2 km as tripKm with ACEPTA verdict`() {
    val raw = """
      Moto
      $39.36
      2 min (278 m)
      Av. Central 100, Valle de Aragón
      12 min (4.2 km)
      Rosarito 24, Jardines de Sn Gabriel, Ecatepec
      Aceptar
    """.trimIndent()

    val result = parser.parse(raw)
    assertTrue(result is OfferParseResult.Success)
    val offer = (result as OfferParseResult.Success).offer
    assertEquals(39.36, offer.fareMxn, 0.01)
    assertEquals(2, offer.pickupMinutes)
    assertEquals(0.278, offer.pickupKm ?: 0.0, 0.001)
    assertEquals(12, offer.tripMinutes)
    assertEquals(4.2, offer.tripKm, 0.01)
    assertTrue(offer.destinationZone?.contains("Rosarito 24") == true)

    val rules = RuleConfig(
      minPerKmEnabled = true,
      minPerKmMxn = 6.0,
      minHourlyEnabled = true,
      minHourlyMxn = 90.0,
      minFareEnabled = false
    )
    val decision = engine.evaluate(offer, rules)
    assertEquals(39.36 / 4.2, decision.effectivePerKmMxn ?: 0.0, 0.01)
    assertEquals(Verdict.ACEPTA, decision.verdict)

    // Also handles split line "2 min\n(278 m)"
    val splitRaw = raw.replace("2 min (278 m)", "2 min\n(278 m)")
    val splitOffer = (parser.parse(splitRaw) as OfferParseResult.Success).offer
    assertEquals(0.278, splitOffer.pickupKm ?: 0.0, 0.001)
    assertEquals(4.2, splitOffer.tripKm, 0.01)
  }

  @Test
  fun `ignores own overlay text such as ACEPTA, NEL, Gan and Racha during visibility and parsing`() {
    assertFalse(
      parser.isDiDiOfferVisible(
        """
        Acepta o Nel
        ACEPTA
        Gan. $60
        Racha 1/2
        Leyendo
        """.trimIndent()
      )
    )

    val mixed = """
      Acepta o Nel
      NEL
      Gan. $120
      Racha 2/3
      Moto
      $48.50
      4 min (1.1 km)
      Origen 10
      14 min (6.8 km)
      Destino 20
      Aceptar
    """.trimIndent()
    val result = parser.parse(mixed) as OfferParseResult.Success
    assertEquals(48.50, result.offer.fareMxn, 0.01)
    assertEquals(6.8, result.offer.tripKm, 0.01)
    assertEquals("Origen 10", result.offer.pickupAddress)
    assertEquals("Destino 20", result.offer.destinationZone)
  }

  @Test
  fun `active trip Finalizar viaje screen with orange button never false-triggers an offer`() {
    val activeTripScreen = """
      12 min (4.2 km)
      $239.81
      Av. Insurgentes Sur 900
      Finalizar viaje
    """.trimIndent()

    assertTrue(parser.isOnActiveTripScreen(activeTripScreen))
    assertFalse(parser.isIdleSearchingMap(activeTripScreen))
    assertFalse(parser.isDiDiOfferVisible(activeTripScreen, orangeAcceptDetected = true))
  }

  @Test
  fun `detects idle searching map vs stacked offer during active trip`() {
    val idleMap = """
      Buscando pedidos en tu zona
      Conectado
      $239.81
    """.trimIndent()
    assertTrue(parser.isIdleSearchingMap(idleMap))
    assertFalse(parser.isOnActiveTripScreen(idleMap))
    assertFalse(parser.isDiDiOfferVisible(idleMap, orangeAcceptDetected = true))

    val stackedOffer = """
      Finalizar viaje
      Moto
      $48.50
      3 min (0.8 km)
      Av. Reforma 100
      14 min (6.8 km)
      Calle Durango 45
      Aceptar
    """.trimIndent()
    assertTrue(parser.isOnActiveTripScreen(stackedOffer))
    assertTrue(parser.isDiDiOfferVisible(stackedOffer, orangeAcceptDetected = true))
    val parsed = parser.parse(stackedOffer, orangeAcceptDetected = true) as OfferParseResult.Success
    assertEquals(48.50, parsed.offer.fareMxn, 0.01)
    assertEquals(6.8, parsed.offer.tripKm, 0.01)
  }
}
