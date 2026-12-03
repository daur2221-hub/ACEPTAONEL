package com.example.domain.engine

import com.example.data.local.OfferEntity
import com.example.domain.model.PickupLimitMode
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Generates a plain-text Spanish changelog ("Registro") for copying to clipboard and sharing in chat.
 * No JSON, no code, concise settings header + one line per offer.
 */
object OfferLogFormatter {

  fun formatPlainTextLog(
    offers: List<OfferEntity>,
    rules: RuleConfig,
    versionName: String,
    versionCode: Int,
    dateLabel: String? = null
  ): String {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    val minKmText = if (rules.minPerKmEnabled) {
      "$${String.format(Locale.US, "%.1f", rules.minPerKmMxn)}/km"
    } else {
      "OFF"
    }
    val minHourlyText = if (rules.minHourlyEnabled) {
      "$${rules.minHourlyMxn.roundToInt()}/h netos"
    } else {
      "OFF"
    }
    val minFareText = if (rules.minFareEnabled) {
      "$${rules.minFareMxn.roundToInt()} MXN"
    } else {
      "Sin minimo"
    }
    val pickupText = if (!rules.maxPickupEnabled) {
      "Sin limite"
    } else if (rules.maxPickupMode == PickupLimitMode.KM) {
      "max ${String.format(Locale.US, "%.1f", rules.maxPickupKm)} km"
    } else {
      "max ${rules.maxPickupMinutes} min"
    }
    val zoneText = if (!rules.avoidZoneEnabled || rules.avoidZones.isEmpty()) {
      "Ninguna"
    } else {
      rules.avoidZones.joinToString(", ")
    }

    return buildString {
      val dateSuffix = dateLabel?.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
      appendLine("REGISTRO ACEPTA O NEL - v$versionName (cod. $versionCode)$dateSuffix")
      appendLine(
        "Reglas: min $minKmText | min $minHourlyText | tarifa min $minFareText | recogida $pickupText | evitar: $zoneText"
      )
      appendLine("Total ofertas: ${offers.size}")
      appendLine("---")
      if (offers.isEmpty()) {
        appendLine("Sin ofertas registradas${dateLabel?.let { " el $it" } ?: " hoy"}.")
      } else {
        offers.forEach { offer ->
          val timeText = dateFormat.format(Date(offer.timestampMillis))
          val ver = offer.appVersion.ifBlank { "v$versionName" }
          val fareText = "$${String.format(Locale.US, "%.2f", offer.fareMxn)}"
          val tripKmText = if (offer.tripKm > 0.0) {
            "${String.format(Locale.US, "%.1f", offer.tripKm)} km"
          } else {
            "km s/d"
          }
          val pickupKmPart = offer.pickupKm?.let { pKm ->
            if (pKm in 0.001..0.999) {
              "${(pKm * 1000).roundToInt()} m"
            } else {
              "${String.format(Locale.US, "%.1f", pKm)} km"
            }
          } ?: "s/d"
          val pickupMinPart = offer.pickupMinutes?.let { "$it min" } ?: "s/d"
          val destText = buildString {
            append(offer.destinationZone?.takeIf { it.isNotBlank() } ?: "Destino s/d")
            if (offer.isRiskZone) append(" [Zona de riesgo]")
          }
          val perKmText = if (offer.tripKm > 0.0) {
            val perKm = offer.effectivePerKmMxn ?: (offer.fareMxn / offer.tripKm)
            "$${String.format(Locale.US, "%.1f", perKm)}/km"
          } else {
            "$/km s/d"
          }
          val totalMin = offer.tripMinutes?.takeIf { it > 0 && offer.tripKm > 0.0 }?.let { tMin ->
            tMin + (offer.pickupMinutes ?: 0)
          }
          val hourlyPart = totalMin?.takeIf { it > 0 }?.let { mins ->
            val h = offer.fareMxn / (mins / 60.0)
            " | $${h.roundToInt()}/h"
          }.orEmpty()
          val profitText = offer.estimatedProfitMxn?.let {
            "$${String.format(Locale.US, "%.1f", it)}"
          } ?: "s/d"
          val verdictLabel = runCatching { Verdict.valueOf(offer.verdictName).labelEs }
            .getOrDefault(offer.verdictName)

          appendLine(
            "$timeText | $ver | $fareText | viaje $tripKmText | rec $pickupKmPart/$pickupMinPart | $destText | $perKmText$hourlyPart | gan $profitText | $verdictLabel: ${offer.reason}"
          )
        }
      }
    }.trimEnd()
  }
}
