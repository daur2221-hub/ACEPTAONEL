package com.example

import com.example.domain.engine.DecisionEngine
import com.example.domain.model.DecisionContext
import com.example.domain.model.FareBandRule
import com.example.domain.model.OfferInput
import com.example.domain.model.PickupLimitMode
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionEngineTest {

  private val engine = DecisionEngine()

  private val allOffRules = RuleConfig(
    minHourlyEnabled = false,
    minPerKmEnabled = false,
    maxPickupEnabled = false,
    maxTripTimeEnabled = false,
    minFareEnabled = false,
    minProfitEnabled = false,
    maxTripDistanceEnabled = false,
    avoidZoneEnabled = false,
    fareBandsEnabled = false,
    rejectionStreakEnabled = false,
    costPerKmMxn = 0.70
  )

  @Test
  fun `no rules enabled returns SIN_REGLA grey verdict`() {
    val offer = OfferInput(fareMxn = 12.0, tripKm = 10.0)
    val result = engine.evaluate(offer, allOffRules)
    assertEquals(Verdict.SIN_REGLA, result.verdict)
    assertTrue(result.evaluatedRules.isEmpty())
  }

  @Test
  fun `disabled rules do not affect verdict`() {
    val rules = allOffRules.copy(
      minFareEnabled = false,
      minFareMxn = 100.0,
      minPerKmEnabled = true,
      minPerKmMxn = 6.0
    )
    val offer = OfferInput(fareMxn = 40.0, tripKm = 4.0) // $10/km, below $100 fare
    val result = engine.evaluate(offer, rules)
    assertEquals(Verdict.ACEPTA, result.verdict)
  }

  @Test
  fun `min fare rule rejects below minimum and accepts at or above minimum without arbitrary 10 percent amber band`() {
    val rules = allOffRules.copy(minFareEnabled = true, minFareMxn = 18.0)

    val bad = engine.evaluate(OfferInput(fareMxn = 15.0, tripKm = 1.5), rules)
    assertEquals(Verdict.NEL, bad.verdict)

    val justAboveMin = engine.evaluate(OfferInput(fareMxn = 19.0, tripKm = 1.5), rules)
    assertEquals(Verdict.ACEPTA, justAboveMin.verdict)

    val good = engine.evaluate(OfferInput(fareMxn = 30.0, tripKm = 2.0), rules)
    assertEquals(Verdict.ACEPTA, good.verdict)
  }

  @Test
  fun `min per km borderline zone gives MAS_O_MENOS between min and min plus 0_5 and ACEPTA above`() {
    val rules = allOffRules.copy(
      minPerKmEnabled = true,
      minPerKmMxn = 6.0,
      costPerKmMxn = 0.70
    )

    // $46.00 / 7.0 km = 6.57 -> 6.6/km -> strictly above 6.5 -> ACEPTA (green)
    val green = engine.evaluate(OfferInput(fareMxn = 46.0, tripKm = 7.0), rules)
    assertEquals(Verdict.ACEPTA, green.verdict)

    // $40.00 / 6.45 km = 6.20/km -> between 6.0 and 6.5 -> MAS_O_MENOS (amber) "justo al limite"
    val amber = engine.evaluate(OfferInput(fareMxn = 40.0, tripKm = 6.45), rules)
    assertEquals(Verdict.MAS_O_MENOS, amber.verdict)
    assertTrue(amber.reason.contains("justo al limite"))

    // < 6.0/km -> NEL (red)
    val red = engine.evaluate(OfferInput(fareMxn = 25.0, tripKm = 5.0), rules)
    assertEquals(Verdict.NEL, red.verdict)
  }

  @Test
  fun `risk zone always triggers NEL and Sin minimo lets remaining rules decide`() {
    val rules = allOffRules.copy(
      minFareEnabled = false,
      minFareMxn = 50.0,
      minPerKmEnabled = true,
      minPerKmMxn = 6.0
    )
    // Fare $15 would fail minFare if enabled, but Sin minimo is active and $/km = 7.5 -> ACEPTA
    val smallFast = engine.evaluate(OfferInput(fareMxn = 15.0, tripKm = 2.0, isRiskZone = false), rules)
    assertEquals(Verdict.ACEPTA, smallFast.verdict)

    // Risk zone overrides even profitable trips -> NEL
    val risky = engine.evaluate(OfferInput(fareMxn = 120.0, tripKm = 5.0, isRiskZone = true), rules)
    assertEquals(Verdict.NEL, risky.verdict)
    assertTrue(risky.reason.contains("Zona de riesgo"))
  }

  @Test
  fun `min per km rule uses trip km only while estimated profit still includes pickup km`() {
    val rules = allOffRules.copy(
      minPerKmEnabled = true,
      minPerKmMxn = 6.0,
      costPerKmMxn = 0.80
    )
    val bad = engine.evaluate(OfferInput(fareMxn = 25.0, tripKm = 5.0), rules)
    assertEquals(Verdict.NEL, bad.verdict)
    assertEquals(5.0, bad.effectivePerKmMxn!!, 0.01)

    // $/km = 50.0 / 4.0 = 12.5 (pickupKm = 1.0 excluded from $/km)
    // profit = 50 - (4 + 1) * 0.80 = 46.0 (pickupKm included in profit)
    val good = engine.evaluate(OfferInput(fareMxn = 50.0, tripKm = 4.0, pickupKm = 1.0), rules)
    assertEquals(Verdict.ACEPTA, good.verdict)
    assertEquals(12.5, good.effectivePerKmMxn!!, 0.01)
    assertEquals(46.0, good.estimatedProfitMxn!!, 0.01)
  }

  @Test
  fun `trip-only dollars per km matches expected benchmarks regardless of pickup km`() {
    val rules = allOffRules.copy(
      minPerKmEnabled = true,
      minPerKmMxn = 6.0,
      costPerKmMxn = 0.70
    )

    // $48.50 / 6.8 km trip = $7.1/km -> passes $6.0/km even with 3.0 km pickup
    val case1 = engine.evaluate(
      OfferInput(fareMxn = 48.50, tripKm = 6.8, pickupKm = 3.0),
      rules
    )
    assertEquals(Verdict.ACEPTA, case1.verdict)
    assertEquals(48.50 / 6.8, case1.effectivePerKmMxn!!, 0.001)
    assertTrue(case1.reason.startsWith("$7.1/km"))
    // Profit = 48.50 - (6.8 + 3.0) * 0.70 = 41.64
    assertEquals(48.50 - 9.8 * 0.70, case1.estimatedProfitMxn!!, 0.001)

    // $38.00 / 11.5 km trip = $3.3/km -> NEL
    val case2 = engine.evaluate(
      OfferInput(fareMxn = 38.00, tripKm = 11.5, pickupKm = 1.5),
      rules
    )
    assertEquals(Verdict.NEL, case2.verdict)
    assertEquals(38.00 / 11.5, case2.effectivePerKmMxn!!, 0.001)
    assertTrue(case2.reason.startsWith("$3.3/km"))

    // $21.00 / 17.4 km trip = $1.2/km -> NEL
    val case3 = engine.evaluate(
      OfferInput(fareMxn = 21.00, tripKm = 17.4, pickupKm = 2.0),
      rules
    )
    assertEquals(Verdict.NEL, case3.verdict)
    assertEquals(21.00 / 17.4, case3.effectivePerKmMxn!!, 0.001)
    assertTrue(case3.reason.startsWith("$1.2/km"))
  }

  @Test
  fun `zero or missing trip km yields PENDIENTE and never invents profit or gives ACEPTA or SIN_REGLA`() {
    val perKmOnly = allOffRules.copy(minPerKmEnabled = true, minPerKmMxn = 6.0)
    val pending = engine.evaluate(
      OfferInput(fareMxn = 45.0, tripKm = 0.0, pickupKm = 2.0),
      perKmOnly
    )
    assertNull(pending.effectivePerKmMxn)
    assertNull(pending.effectiveHourlyMxn)
    assertNull(pending.estimatedProfitMxn)
    assertEquals(Verdict.PENDIENTE, pending.verdict)
    assertEquals("No se pudo leer la distancia del viaje", pending.reason)

    val withMinFare = perKmOnly.copy(minFareEnabled = true, minFareMxn = 20.0)
    val alsoPending = engine.evaluate(
      OfferInput(fareMxn = 45.0, tripKm = 0.0, pickupKm = 2.0),
      withMinFare
    )
    assertNull(alsoPending.effectivePerKmMxn)
    assertNull(alsoPending.effectiveHourlyMxn)
    assertNull(alsoPending.estimatedProfitMxn)
    assertEquals(Verdict.PENDIENTE, alsoPending.verdict)
    assertFalse(alsoPending.reason.contains("Sin reglas"))
  }

  @Test
  fun `min hourly rule applies only when trip duration is present`() {
    val rules = allOffRules.copy(minHourlyEnabled = true, minHourlyMxn = 150.0)

    // No tripMinutes -> minHourly does not apply -> SIN_REGLA if no other rule enabled
    val noDuration = engine.evaluate(OfferInput(fareMxn = 20.0, tripKm = 3.0, tripMinutes = null), rules)
    assertEquals(Verdict.SIN_REGLA, noDuration.verdict)
    assertNull(noDuration.effectiveHourlyMxn)

    // 40 MXN for 30 min = $80/h -> NEL
    val slowTrip = engine.evaluate(OfferInput(fareMxn = 40.0, tripKm = 4.0, tripMinutes = 30), rules)
    assertEquals(Verdict.NEL, slowTrip.verdict)
    assertEquals(80.0, slowTrip.effectiveHourlyMxn ?: 0.0, 0.1)

    // 60 MXN for 20 min = $180/h -> ACEPTA
    val fastTrip = engine.evaluate(OfferInput(fareMxn = 60.0, tripKm = 4.0, tripMinutes = 20), rules)
    assertEquals(Verdict.ACEPTA, fastTrip.verdict)
  }

  @Test
  fun `max pickup rule works in both km and minutes modes`() {
    val kmRules = allOffRules.copy(
      maxPickupEnabled = true,
      maxPickupMode = PickupLimitMode.KM,
      maxPickupKm = 3.0
    )
    assertEquals(
      Verdict.NEL,
      engine.evaluate(OfferInput(fareMxn = 50.0, tripKm = 4.0, pickupKm = 3.5), kmRules).verdict
    )
    assertEquals(
      Verdict.ACEPTA,
      engine.evaluate(OfferInput(fareMxn = 50.0, tripKm = 4.0, pickupKm = 2.0), kmRules).verdict
    )

    val minRules = allOffRules.copy(
      maxPickupEnabled = true,
      maxPickupMode = PickupLimitMode.MINUTES,
      maxPickupMinutes = 7
    )
    assertEquals(
      Verdict.NEL,
      engine.evaluate(OfferInput(fareMxn = 50.0, tripKm = 4.0, pickupMinutes = 9), minRules).verdict
    )
    assertEquals(
      Verdict.ACEPTA,
      engine.evaluate(OfferInput(fareMxn = 50.0, tripKm = 4.0, pickupMinutes = 4), minRules).verdict
    )
  }

  @Test
  fun `max trip time rule rejects trips exceeding configured minutes`() {
    val rules = allOffRules.copy(maxTripTimeEnabled = true, maxTripMinutes = 20)
    assertEquals(
      Verdict.NEL,
      engine.evaluate(OfferInput(fareMxn = 80.0, tripKm = 5.0, tripMinutes = 25), rules).verdict
    )
    assertEquals(
      Verdict.ACEPTA,
      engine.evaluate(OfferInput(fareMxn = 80.0, tripKm = 5.0, tripMinutes = 14), rules).verdict
    )
  }

  @Test
  fun `min profit and max trip distance configurable rules`() {
    val rules = allOffRules.copy(
      minProfitEnabled = true,
      minProfitMxn = 25.0,
      maxTripDistanceEnabled = true,
      maxTripDistanceKm = 8.0,
      costPerKmMxn = 1.0
    )
    // Profit = 30 - 6 = 24 < 25 -> NEL
    assertEquals(
      Verdict.NEL,
      engine.evaluate(OfferInput(fareMxn = 30.0, tripKm = 6.0), rules).verdict
    )
    // Distance 9.0 > 8.0 -> NEL
    assertEquals(
      Verdict.NEL,
      engine.evaluate(OfferInput(fareMxn = 90.0, tripKm = 9.0), rules).verdict
    )
    // Distance 5.0 <= 8.0, Profit = 40 - 5 = 35 >= 25 -> ACEPTA
    assertEquals(
      Verdict.ACEPTA,
      engine.evaluate(OfferInput(fareMxn = 40.0, tripKm = 5.0), rules).verdict
    )
  }

  @Test
  fun `avoid zone rule rejects long trips to avoided zone`() {
    val rules = allOffRules.copy(
      avoidZoneEnabled = true,
      avoidZones = listOf("Ecatepec"),
      avoidZoneMinKm = 15.0
    )
    // Accent/case insensitive over 15 km -> NEL
    val longToAvoid = OfferInput(
      fareMxn = 150.0,
      tripKm = 16.5,
      destinationZone = "Av. Central 120, Jardines de Morelos, Ecatepec de Morelos, Méx."
    )
    assertEquals(Verdict.NEL, engine.evaluate(longToAvoid, rules).verdict)

    // Short trip <= 15 km -> MAS_O_MENOS
    val shortToAvoid = OfferInput(
      fareMxn = 70.0,
      tripKm = 6.0,
      destinationZone = "Ecatepec"
    )
    assertEquals(Verdict.MAS_O_MENOS, engine.evaluate(shortToAvoid, rules).verdict)
  }

  @Test
  fun `avoid zone matches aliases GAM and ALL_CDMX and ignores street or colonia names`() {
    val gamRules = allOffRules.copy(
      avoidZoneEnabled = true,
      avoidZones = listOf("Gustavo A. Madero", "Álvaro Obregón"),
      avoidZoneMinKm = null
    )
    // GAM alias expands to Gustavo A. Madero -> NEL
    val gamOffer = OfferInput(
      fareMxn = 60.0,
      tripKm = 5.0,
      destinationZone = "Calz. de Guadalupe 400, Lindavista, GAM, CDMX"
    )
    assertEquals(Verdict.NEL, engine.evaluate(gamOffer, gamRules).verdict)

    // Street "Calle Álvaro Obregón 85, Roma Norte" has no alcaldía -> must NOT fire false NEL
    val streetOnlyOffer = OfferInput(
      fareMxn = 60.0,
      tripKm = 5.0,
      destinationZone = "Calle Álvaro Obregón 85, Roma Norte"
    )
    assertEquals(Verdict.SIN_REGLA, engine.evaluate(streetOnlyOffer, gamRules).verdict)

    // "Col. Benito Juárez, Nezahualcóyotl" must match Nezahualcóyotl, NOT Benito Juárez
    val bjRules = allOffRules.copy(
      avoidZoneEnabled = true,
      avoidZones = listOf("Benito Juárez"),
      avoidZoneMinKm = null
    )
    val colBjInNeza = OfferInput(
      fareMxn = 60.0,
      tripKm = 5.0,
      destinationZone = "Calle 7 #12, Col. Benito Juárez, Nezahualcóyotl, Méx."
    )
    assertEquals(Verdict.SIN_REGLA, engine.evaluate(colBjInNeza, bjRules).verdict)

    // "Toda la Ciudad de México" covers all 16 alcaldías and generic CDMX
    val allCdmxRules = allOffRules.copy(
      avoidZoneEnabled = true,
      avoidZones = listOf(com.example.domain.model.ZoneCatalog.ALL_CDMX),
      avoidZoneMinKm = null
    )
    val coyoacanOffer = OfferInput(
      fareMxn = 60.0,
      tripKm = 5.0,
      destinationZone = "Av. Universidad 1500, Coyoacán, Ciudad de México"
    )
    assertEquals(Verdict.NEL, engine.evaluate(coyoacanOffer, allCdmxRules).verdict)
  }

  @Test
  fun `personal fare bands evaluate ranges and pickup conditions`() {
    val bands = listOf(
      FareBandRule(
        id = "b1",
        name = "Banda $45-55",
        minFareMxn = 45.0,
        maxFareMxn = 55.0,
        minKm = 5.0,
        maxKm = 8.0,
        maxPickupMinutes = 7,
        targetVerdict = Verdict.ACEPTA
      ),
      FareBandRule(
        id = "b2",
        name = "Banda $18-25 rápida",
        minFareMxn = 18.0,
        maxFareMxn = 25.0,
        maxPickupMinutes = 3,
        targetVerdict = Verdict.MAS_O_MENOS
      )
    )
    val rules = allOffRules.copy(fareBandsEnabled = true, fareBands = bands)

    // Matches b1 with pickup < 7 min -> ACEPTA
    assertEquals(
      Verdict.ACEPTA,
      engine.evaluate(OfferInput(fareMxn = 50.0, tripKm = 6.0, pickupMinutes = 5), rules).verdict
    )

    // Matches b2 with pickup < 3 min -> MAS_O_MENOS
    assertEquals(
      Verdict.MAS_O_MENOS,
      engine.evaluate(OfferInput(fareMxn = 22.0, tripKm = 2.0, pickupMinutes = 2), rules).verdict
    )

    // Matches b2 fare but pickup 6 min > 3 min -> NEL
    assertEquals(
      Verdict.NEL,
      engine.evaluate(OfferInput(fareMxn = 22.0, tripKm = 2.0, pickupMinutes = 6), rules).verdict
    )

    // Outside all bands when only bands enabled -> SIN_REGLA
    assertEquals(
      Verdict.SIN_REGLA,
      engine.evaluate(OfferInput(fareMxn = 80.0, tripKm = 4.0, pickupMinutes = 2), rules).verdict
    )
  }

  @Test
  fun `rejection streak rule triggers on third offer after max consecutive rejections`() {
    val rules = allOffRules.copy(
      rejectionStreakEnabled = true,
      maxConsecutiveRejections = 2,
      streakOverrideMinFareMxn = 35.0
    )

    // Streak = 2 (third offer), fare >= 35 -> ACEPTA
    val thirdGood = engine.evaluate(
      OfferInput(fareMxn = 36.0, tripKm = 5.0),
      rules,
      DecisionContext(currentRejectionStreak = 2)
    )
    assertEquals(Verdict.ACEPTA, thirdGood.verdict)

    // Streak = 2, fare < 35 -> NEL
    val thirdTooLow = engine.evaluate(
      OfferInput(fareMxn = 28.0, tripKm = 3.0),
      rules,
      DecisionContext(currentRejectionStreak = 2)
    )
    assertEquals(Verdict.NEL, thirdTooLow.verdict)
  }

  @Test
  fun `worst verdict wins when enabled rules disagree`() {
    val rules = allOffRules.copy(
      minFareEnabled = true,
      minFareMxn = 18.0,
      minPerKmEnabled = true,
      minPerKmMxn = 8.0
    )
    // Fare $30 passes minFare ($18 ACEPTA), but 10 km = $3/km fails minPerKm ($8 NEL) -> NEL wins
    val result = engine.evaluate(OfferInput(fareMxn = 30.0, tripKm = 10.0), rules)
    assertEquals(Verdict.NEL, result.verdict)
  }
}
