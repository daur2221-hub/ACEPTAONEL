package com.example.domain.engine

import com.example.domain.model.DecisionContext
import com.example.domain.model.DecisionResult
import com.example.domain.model.FareBandRule
import com.example.domain.model.OfferInput
import com.example.domain.model.PickupLimitMode
import com.example.domain.model.RuleConfig
import com.example.domain.model.RuleEvaluation
import com.example.domain.model.Verdict
import com.example.domain.model.ZoneMatcher
import kotlin.math.roundToInt

/**
 * Pure, stateless decision engine for DiDi delivery offers in Mexico (MXN).
 * Evaluates only enabled rules. Worst verdict wins: NEL > MAS_O_MENOS > ACEPTA.
 * If no enabled rule applies to the offer, returns SIN_REGLA.
 */
class DecisionEngine {

  fun evaluate(
    offer: OfferInput,
    rules: RuleConfig,
    context: DecisionContext = DecisionContext()
  ): DecisionResult {
    if (offer.tripKm <= 0.0) {
      return DecisionResult(
        verdict = Verdict.PENDIENTE,
        reason = "No se pudo leer la distancia del viaje",
        estimatedProfitMxn = null,
        effectivePerKmMxn = null,
        effectiveHourlyMxn = null,
        evaluatedRules = emptyList()
      )
    }

    val safeTripKm = offer.tripKm.coerceAtLeast(0.0)
    val safePickupKm = (offer.pickupKm ?: 0.0).coerceAtLeast(0.0)
    val totalKm = safeTripKm + safePickupKm
    val estimatedProfit = offer.fareMxn - (totalKm * rules.costPerKmMxn)
    val effectivePerKm: Double = offer.fareMxn / offer.tripKm
    val totalTripMinutes =
      if (offer.tripMinutes != null && offer.tripMinutes > 0) {
        offer.tripMinutes + (offer.pickupMinutes ?: 0)
      } else {
        null
      }
    val effectiveHourly =
      if (totalTripMinutes != null && totalTripMinutes > 0) {
        offer.fareMxn / (totalTripMinutes / 60.0)
      } else {
        null
      }

    val evaluations = mutableListOf<RuleEvaluation>()

    // 0. Zona de riesgo detectada en tarjeta DiDi (siempre NEL)
    if (offer.isRiskZone) {
      evaluations += RuleEvaluation(
        ruleName = "Zona de riesgo",
        verdict = Verdict.NEL,
        reason = "Zona de riesgo en destino",
        isHardRule = true
      )
    }

    // 1. Tarifa mínima
    if (rules.minFareEnabled) {
      val minFare = rules.minFareMxn
      when {
        offer.fareMxn < minFare -> {
          evaluations += RuleEvaluation(
            ruleName = "Tarifa mínima",
            verdict = Verdict.NEL,
            reason = "Tarifa $${formatAmount(offer.fareMxn)} < mín $${formatAmount(minFare)}",
            isHardRule = true
          )
        }
        else -> {
          evaluations += RuleEvaluation(
            ruleName = "Tarifa mínima",
            verdict = Verdict.ACEPTA,
            reason = "Tarifa $${formatAmount(offer.fareMxn)} OK",
            isHardRule = true
          )
        }
      }
    }

    // 2. Minimo $ por km - solo distancia del viaje, sin incluir recogida
    if (rules.minPerKmEnabled) {
      val minKm = rules.minPerKmMxn
      val borderlineUpper = minKm + 0.5
      when {
        effectivePerKm < minKm -> {
          evaluations += RuleEvaluation(
            ruleName = "Min $/km",
            verdict = Verdict.NEL,
            reason = "$${formatDecimal(effectivePerKm)}/km < min $${formatDecimal(minKm)}/km",
            isHardRule = true
          )
        }
        effectivePerKm <= borderlineUpper -> {
          evaluations += RuleEvaluation(
            ruleName = "Min $/km",
            verdict = Verdict.MAS_O_MENOS,
            reason = "$${formatDecimal(effectivePerKm)}/km justo al limite",
            isHardRule = false
          )
        }
        else -> {
          evaluations += RuleEvaluation(
            ruleName = "Min $/km",
            verdict = Verdict.ACEPTA,
            reason = "$${formatDecimal(effectivePerKm)}/km",
            isHardRule = true
          )
        }
      }
    }

    // 3. Mínimo $ por hora (solo aplica por oferta cuando incluye duración de viaje)
    if (rules.minHourlyEnabled && effectiveHourly != null) {
      val minH = rules.minHourlyMxn
      when {
        effectiveHourly < minH -> {
          evaluations += RuleEvaluation(
            ruleName = "Mín $/hora",
            verdict = Verdict.NEL,
            reason = "$${effectiveHourly.roundToInt()}/h < mín $${minH.roundToInt()}/h",
            isHardRule = true
          )
        }
        else -> {
          evaluations += RuleEvaluation(
            ruleName = "Mín $/hora",
            verdict = Verdict.ACEPTA,
            reason = "$${effectiveHourly.roundToInt()}/h",
            isHardRule = true
          )
        }
      }
    }

    // 4. Recogida máxima (km o minutos)
    if (rules.maxPickupEnabled) {
      when (rules.maxPickupMode) {
        PickupLimitMode.KM -> {
          offer.pickupKm?.let { pKm ->
            when {
              pKm > rules.maxPickupKm -> {
                evaluations += RuleEvaluation(
                  ruleName = "Recogida máx",
                  verdict = Verdict.NEL,
                  reason = "Recogida ${formatDecimal(pKm)} km > máx ${formatDecimal(rules.maxPickupKm)} km",
                  isHardRule = true
                )
              }
              pKm > rules.maxPickupKm * 0.85 -> {
                evaluations += RuleEvaluation(
                  ruleName = "Recogida máx",
                  verdict = Verdict.MAS_O_MENOS,
                  reason = "Recogida al límite (${formatDecimal(pKm)} km)",
                  isHardRule = false
                )
              }
              else -> {
                evaluations += RuleEvaluation(
                  ruleName = "Recogida máx",
                  verdict = Verdict.ACEPTA,
                  reason = "Recogida ${formatDecimal(pKm)} km OK",
                  isHardRule = true
                )
              }
            }
          }
        }
        PickupLimitMode.MINUTES -> {
          offer.pickupMinutes?.let { pMin ->
            when {
              pMin > rules.maxPickupMinutes -> {
                evaluations += RuleEvaluation(
                  ruleName = "Recogida máx",
                  verdict = Verdict.NEL,
                  reason = "Recogida ${pMin} min > máx ${rules.maxPickupMinutes} min",
                  isHardRule = true
                )
              }
              pMin >= rules.maxPickupMinutes -> {
                evaluations += RuleEvaluation(
                  ruleName = "Recogida máx",
                  verdict = Verdict.MAS_O_MENOS,
                  reason = "Recogida al límite (${pMin} min)",
                  isHardRule = false
                )
              }
              else -> {
                evaluations += RuleEvaluation(
                  ruleName = "Recogida máx",
                  verdict = Verdict.ACEPTA,
                  reason = "Recogida ${pMin} min OK",
                  isHardRule = true
                )
              }
            }
          }
        }
      }
    }

    // 5. Tiempo máximo de viaje
    if (rules.maxTripTimeEnabled && offer.tripMinutes != null) {
      when {
        offer.tripMinutes > rules.maxTripMinutes -> {
          evaluations += RuleEvaluation(
            ruleName = "Tiempo máx",
            verdict = Verdict.NEL,
            reason = "Viaje ${offer.tripMinutes} min > máx ${rules.maxTripMinutes} min",
            isHardRule = true
          )
        }
        offer.tripMinutes >= (rules.maxTripMinutes * 0.9).roundToInt() -> {
          evaluations += RuleEvaluation(
            ruleName = "Tiempo máx",
            verdict = Verdict.MAS_O_MENOS,
            reason = "Duración justa (${offer.tripMinutes} min)",
            isHardRule = false
          )
        }
        else -> {
          evaluations += RuleEvaluation(
            ruleName = "Tiempo máx",
            verdict = Verdict.ACEPTA,
            reason = "Viaje ${offer.tripMinutes} min OK",
            isHardRule = true
          )
        }
      }
    }

    // 6. Ganancia mínima por viaje (configurable, sin valor predefinido)
    if (rules.minProfitEnabled && rules.minProfitMxn != null) {
      val minP = rules.minProfitMxn
      when {
        estimatedProfit < minP -> {
          evaluations += RuleEvaluation(
            ruleName = "Ganancia mín",
            verdict = Verdict.NEL,
            reason = "Ganancia $${formatAmount(estimatedProfit)} < mín $${formatAmount(minP)}",
            isHardRule = true
          )
        }
        estimatedProfit < minP * 1.10 -> {
          evaluations += RuleEvaluation(
            ruleName = "Ganancia mín",
            verdict = Verdict.MAS_O_MENOS,
            reason = "Ganancia justa ($${formatAmount(estimatedProfit)})",
            isHardRule = false
          )
        }
        else -> {
          evaluations += RuleEvaluation(
            ruleName = "Ganancia mín",
            verdict = Verdict.ACEPTA,
            reason = "Ganancia $${formatAmount(estimatedProfit)} OK",
            isHardRule = true
          )
        }
      }
    }

    // 7. Distancia máxima del viaje (configurable, sin valor predefinido)
    if (rules.maxTripDistanceEnabled && rules.maxTripDistanceKm != null) {
      val maxDist = rules.maxTripDistanceKm
      when {
        offer.tripKm > maxDist -> {
          evaluations += RuleEvaluation(
            ruleName = "Distancia máx",
            verdict = Verdict.NEL,
            reason = "Distancia ${formatDecimal(offer.tripKm)} km > máx ${formatDecimal(maxDist)} km",
            isHardRule = true
          )
        }
        offer.tripKm >= maxDist * 0.90 -> {
          evaluations += RuleEvaluation(
            ruleName = "Distancia máx",
            verdict = Verdict.MAS_O_MENOS,
            reason = "Distancia cercana al límite (${formatDecimal(offer.tripKm)} km)",
            isHardRule = false
          )
        }
        else -> {
          evaluations += RuleEvaluation(
            ruleName = "Distancia máx",
            verdict = Verdict.ACEPTA,
            reason = "${formatDecimal(offer.tripKm)} km OK",
            isHardRule = true
          )
        }
      }
    }

    // 8. Zona a evitar (regla personal opcional — solo por alcaldía/municipio parseado con confianza)
    if (rules.avoidZoneEnabled && rules.avoidZones.isNotEmpty() && !offer.destinationZone.isNullOrBlank()) {
      val matchedZone = ZoneMatcher.findAvoidedZoneMatch(offer.destinationZone, rules.avoidZones)
      if (matchedZone != null) {
        val minDist = rules.avoidZoneMinKm
        val distanceTriggers = minDist == null || minDist <= 0.0 || offer.tripKm > minDist
        if (distanceTriggers) {
          val distMsg = if (minDist != null && minDist > 0.0) " (>${formatDecimal(minDist)} km)" else ""
          evaluations += RuleEvaluation(
            ruleName = "Zona a evitar",
            verdict = Verdict.NEL,
            reason = "Zona evitada: $matchedZone$distMsg",
            isHardRule = true
          )
        } else {
          evaluations += RuleEvaluation(
            ruleName = "Zona a evitar",
            verdict = Verdict.MAS_O_MENOS,
            reason = "Hacia $matchedZone pero < ${formatDecimal(minDist)} km",
            isHardRule = false
          )
        }
      }
    }

    // 9. Bandas de tarifa personalizadas (regla personal opcional)
    if (rules.fareBandsEnabled) {
      val activeBands = rules.fareBands.filter { it.enabled }
      val bandEval = evaluateFareBands(offer, activeBands)
      if (bandEval != null) {
        evaluations += bandEval
      }
    }

    // 10. Racha de rechazos (regla personal opcional)
    if (rules.rejectionStreakEnabled && context.currentRejectionStreak >= rules.maxConsecutiveRejections) {
      if (offer.fareMxn >= rules.streakOverrideMinFareMxn) {
        evaluations += RuleEvaluation(
          ruleName = "Racha rechazos",
          verdict = Verdict.ACEPTA,
          reason = "Racha ${context.currentRejectionStreak}/${rules.maxConsecutiveRejections}: acepta ≥ $${formatAmount(rules.streakOverrideMinFareMxn)}",
          isHardRule = false
        )
      } else {
        evaluations += RuleEvaluation(
          ruleName = "Racha rechazos",
          verdict = Verdict.NEL,
          reason = "Racha ${context.currentRejectionStreak}/${rules.maxConsecutiveRejections}: requiere ≥ $${formatAmount(rules.streakOverrideMinFareMxn)}",
          isHardRule = true
        )
      }
    }

    if (evaluations.isEmpty()) {
      return DecisionResult(
        verdict = Verdict.SIN_REGLA,
        reason = "Sin reglas activas para esta oferta",
        estimatedProfitMxn = estimatedProfit,
        effectivePerKmMxn = effectivePerKm,
        effectiveHourlyMxn = effectiveHourly,
        evaluatedRules = emptyList()
      )
    }

    val finalVerdict = Verdict.worstOf(evaluations.map { it.verdict })
    val primaryReason = buildPrimaryReason(finalVerdict, evaluations, effectivePerKm, estimatedProfit)

    return DecisionResult(
      verdict = finalVerdict,
      reason = primaryReason,
      estimatedProfitMxn = estimatedProfit,
      effectivePerKmMxn = effectivePerKm,
      effectiveHourlyMxn = effectiveHourly,
      evaluatedRules = evaluations
    )
  }

  private fun evaluateFareBands(
    offer: OfferInput,
    bands: List<FareBandRule>
  ): RuleEvaluation? {
    if (bands.isEmpty()) return null

    val rangeCandidates = bands.filter { band ->
      val fareMatches = offer.fareMxn >= band.minFareMxn && offer.fareMxn <= band.maxFareMxn
      val kmMatches = (band.minKm == null || offer.tripKm >= band.minKm) &&
        (band.maxKm == null || offer.tripKm <= band.maxKm)
      fareMatches && kmMatches
    }

    if (rangeCandidates.isEmpty()) return null

    val passingBand = rangeCandidates.firstOrNull { band ->
      band.maxPickupMinutes == null ||
        offer.pickupMinutes == null ||
        offer.pickupMinutes <= band.maxPickupMinutes
    }

    return if (passingBand != null) {
      val pickupText = passingBand.maxPickupMinutes?.let { " · recogida ≤${it}m" }.orEmpty()
      RuleEvaluation(
        ruleName = "Banda: ${passingBand.name}",
        verdict = passingBand.targetVerdict,
        reason = "${passingBand.name}$pickupText",
        isHardRule = passingBand.targetVerdict == Verdict.NEL
      )
    } else {
      val failedBand = rangeCandidates.first()
      RuleEvaluation(
        ruleName = "Banda: ${failedBand.name}",
        verdict = Verdict.NEL,
        reason = "${failedBand.name}: recogida > ${failedBand.maxPickupMinutes} min",
        isHardRule = true
      )
    }
  }

  private fun buildPrimaryReason(
    verdict: Verdict,
    evaluations: List<RuleEvaluation>,
    effectivePerKm: Double?,
    estimatedProfit: Double?
  ): String {
    val worstRule = evaluations.firstOrNull { it.verdict == verdict }
    val perKmPart = effectivePerKm?.let { "$${formatDecimal(it)}/km" } ?: "$/km no disponible"
    val profitPart = estimatedProfit?.let { "Ganancia $${formatAmount(it)}" } ?: "Ganancia no disponible"
    return when (verdict) {
      Verdict.NEL -> worstRule?.reason ?: "No cumple las reglas"
      Verdict.MAS_O_MENOS -> worstRule?.reason ?: "Viaje justo - $perKmPart"
      Verdict.ACEPTA -> "$perKmPart - $profitPart"
      Verdict.SIN_REGLA -> "Sin reglas aplicables"
      Verdict.PENDIENTE -> "No se pudo leer la distancia del viaje"
    }
  }

  private fun formatAmount(value: Double): String {
    return if (value % 1.0 == 0.0) {
      value.roundToInt().toString()
    } else {
      String.format(java.util.Locale.US, "%.1f", value)
    }
  }

  private fun formatDecimal(value: Double): String {
    return String.format(java.util.Locale.US, "%.1f", value)
  }
}
