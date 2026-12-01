package com.example.domain.engine

import com.example.domain.model.OfferInput
import com.example.domain.model.RegexConfig

sealed interface OfferParseResult {
  data class Success(val offer: OfferInput) : OfferParseResult
  data class Failure(
    val reason: String,
    val partialFare: Double? = null,
    val partialKm: Double? = null,
    val partialPickupMinutes: Int? = null,
    val rawText: String = ""
  ) : OfferParseResult
}

/**
 * Pure on-device parser & detector for verified DiDi Conductor bottom-card offers in Mexico (MXN).
 *
 * Verified real offer layout (bottom card over map):
 * - Top of card: "Moto" / "Express" / "Taxi" label
 * - Large fare alone (e.g. "88.60" or "$88.60", with NO "Tarifa" prefix)
 * - Optional extra line: "3.22 de tarifa base dinámica" / "$16.00 adicionales" (extra money, not fare or multiplier)
 * - Rating/trips line: "5.00 · 10 viajes" (ignored)
 * - Pickup line: "6 min (1.8 km)" or "6 min · 1.8 km" followed by pickup address
 * - Trip line: "28 min (14.4 km)" or "28 min · 14.4 km" followed by destination address
 * - Optional "Zona de riesgo" tag near destination
 * - Bottom CTA button: "Aceptar"
 *
 * Ignores top-of-screen map text ("Rechazo permitido", "$239.81", map surge "1.2X"/"1.4X"/"2.0X", banners).
 */
class OfferParser {

  private val cardHeaderRegex = Regex(
    """\b(?:DiDi\s+)?(?:Moto|Express|Taxi)\b""",
    RegexOption.IGNORE_CASE
  )
  private val acceptRegex = Regex("""\bAceptar\b""", RegexOption.IGNORE_CASE)
  private val riskZoneRegex = Regex("""\bzona\s+(?:de\s+)?riesgo\b""", RegexOption.IGNORE_CASE)
  private val ratingTripsRegex = Regex("""\bviajes?\b|[★☆]""", RegexOption.IGNORE_CASE)
  private val legRegex = Regex(
    """(\d+)\s*min(?:\s*[\(\[·•\-|,/y]?\s*|\s+)(\d+(?:[.,]\d{1,2})?)\s*km\s*[\)\]]?""",
    RegexOption.IGNORE_CASE
  )

  fun isDiDiOfferVisible(rawText: String, orangeAcceptDetected: Boolean = false): Boolean {
    if (rawText.isBlank()) return false
    val hasHeader = cardHeaderRegex.containsMatchIn(rawText)
    val hasAccept = acceptRegex.containsMatchIn(rawText) || orangeAcceptDetected
    if (hasHeader && hasAccept) return true
    // Allow fallback when card header is visible alongside at least one leg line & amount
    val hasLeg = legRegex.containsMatchIn(rawText)
    val hasFareLike = Regex("""\$?\s*\d{2,4}(?:[.,]\d{2})\b""").containsMatchIn(rawText)
    return (hasHeader || hasAccept) && hasLeg && hasFareLike
  }

  fun offerFingerprint(offer: OfferInput): String {
    val fareKey = String.format(java.util.Locale.US, "%.2f", offer.fareMxn)
    val pickupKey = normalizeAddress(offer.pickupAddress)
    val destKey = normalizeAddress(offer.destinationZone)
    val tripKmKey = String.format(java.util.Locale.US, "%.1f", offer.tripKm)
    return "$fareKey|$tripKmKey|$pickupKey|$destKey|${offer.isRiskZone}"
  }

  fun parse(
    rawText: String,
    config: RegexConfig = RegexConfig(),
    orangeAcceptDetected: Boolean = false
  ): OfferParseResult {
    if (rawText.isBlank()) {
      return OfferParseResult.Failure(reason = "No se detectó texto en pantalla", rawText = rawText)
    }

    val allLines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val cardLines = extractBottomCardLines(allLines)
    val cardText = cardLines.joinToString("\n")

    val hasCardMarkers = isDiDiOfferVisible(rawText, orangeAcceptDetected)
    val additionalMxn = extractLabeledAmount(
      cardText,
      """\$?\s*(\d+(?:[.,]\d{1,2})?)\s*adicionales?\b"""
    )
    val dynamicBaseMxn = extractLabeledAmount(
      cardText,
      """\$?\s*(\d+(?:[.,]\d{1,2})?)\s*de\s*tarifa\s*base"""
    )
    val surgeMultiplier = extractDouble(cardText, """\b(\d+(?:[.,]\d{1,2})?)\s*x\b""")

    val fare = extractMainFare(cardLines, config.farePattern)

    val legMatches = mutableListOf<LegMatch>()
    cardLines.forEachIndexed { index, line ->
      val match = legRegex.find(line)
      if (match != null) {
        val minutes = match.groupValues[1].toIntOrNull()
        val km = match.groupValues[2].replace(",", ".").toDoubleOrNull()
        if (minutes != null && km != null) {
          val address = findAddressAfterLine(cardLines, index)
          legMatches += LegMatch(
            lineIndex = index,
            minutes = minutes,
            km = km,
            address = address
          )
        }
      }
    }

    val pickupLeg = legMatches.getOrNull(0)
    val tripLeg = legMatches.getOrNull(1)

    val pickupMinutes = pickupLeg?.minutes
      ?: extractInt(cardText, config.pickupMinutesPattern)
    val pickupKm = pickupLeg?.km
      ?: extractDouble(cardText, config.pickupKmPattern)
    val tripMinutes = tripLeg?.minutes
      ?: extractInt(cardText, config.tripMinutesPattern)
    val tripKm = tripLeg?.km
      ?: if (legMatches.isEmpty()) extractDouble(cardText, config.tripKmPattern) else null

    val isRiskZone = riskZoneRegex.containsMatchIn(cardText)
    val pickupAddress = pickupLeg?.address?.let { cleanAddress(it) }
    val rawDest = tripLeg?.address ?: extractString(cardText, config.destinationPattern)
    val destinationAddress = rawDest?.let { cleanAddress(it) }?.takeIf { it.isNotBlank() }

    if (fare == null || fare <= 0.0 || (!hasCardMarkers && legMatches.isEmpty())) {
      val missing = buildList {
        if (fare == null || fare <= 0.0) add("tarifa")
        if (!hasCardMarkers && legMatches.isEmpty()) add("tarjeta de oferta DiDi")
      }
      return OfferParseResult.Failure(
        reason = "Falta: ${missing.joinToString(", ")}",
        partialFare = fare,
        partialKm = tripKm,
        partialPickupMinutes = pickupMinutes,
        rawText = rawText
      )
    }

    // Do NOT discard an offer when one field (e.g. pickup min/km or trip min/km) is missing.
    // Missing tripKm stays 0.0 so DecisionEngine marks $/km unavailable and lets other rules decide.
    return OfferParseResult.Success(
      OfferInput(
        fareMxn = fare,
        tripKm = (tripKm ?: 0.0).coerceAtLeast(0.0),
        pickupMinutes = pickupMinutes?.takeIf { it > 0 },
        pickupKm = pickupKm?.takeIf { it >= 0.0 },
        tripMinutes = tripMinutes?.takeIf { it > 0 },
        pickupAddress = pickupAddress,
        destinationZone = destinationAddress,
        isRiskZone = isRiskZone,
        surgeMultiplier = surgeMultiplier,
        additionalMxn = additionalMxn,
        dynamicBaseMxn = dynamicBaseMxn,
        rawText = rawText
      )
    )
  }

  /**
   * Slices lines starting from the bottom-card service header ("Moto", "Express", "Taxi")
   * down to "Aceptar", ignoring map text above the card ("Rechazo permitido", "$239.81",
   * map surge chips "1.2X".."2.0X", and referral banners).
   */
  private fun extractBottomCardLines(lines: List<String>): List<String> {
    if (lines.isEmpty()) return emptyList()

    val headerIndex = lines.indexOfLast { line ->
      cardHeaderRegex.containsMatchIn(line) &&
        !line.lowercase().contains("aceptar") &&
        line.length <= 32
    }
    val startIndex = if (headerIndex >= 0) headerIndex else 0

    val acceptIndex = lines.indexOfLast { acceptRegex.containsMatchIn(it) }
    val endIndex = if (acceptIndex > startIndex) acceptIndex else lines.lastIndex

    return lines.subList(startIndex, (endIndex + 1).coerceAtMost(lines.size))
      .filterNot { isGlobalMapNoise(it) }
  }

  private fun isGlobalMapNoise(line: String): Boolean {
    val lower = line.lowercase()
    return lower.contains("rechazo permitido") ||
      lower.contains("aceptación") ||
      lower.contains("invita a un amigo") ||
      lower.contains("bono de referencia")
  }

  private fun isCardNonFareLine(line: String): Boolean {
    val lower = line.lowercase()
    if (lower.contains("adicional") || lower.contains("tarifa base")) return true
    if (ratingTripsRegex.containsMatchIn(line)) return true
    if (legRegex.containsMatchIn(line)) return true
    if (Regex("""^\d+(?:[.,]\d+)?\s*x$""", RegexOption.IGNORE_CASE).matches(line)) return true
    if (Regex("""^(?:5[.,]00|4[.,]\d{2})$""").matches(line)) return true
    if (lower.contains("km") || lower.contains("min")) return true
    return false
  }

  private fun extractMainFare(lines: List<String>, farePattern: String): Double? {
    val explicitDollarRegex = runCatching {
      Regex(farePattern, setOf(RegexOption.IGNORE_CASE))
    }.getOrNull()
    val standaloneDecimalFareRegex = Regex("""^\$?\s*(\d{2,4}[.,]\d{2})\s*(?:mxn)?$""", RegexOption.IGNORE_CASE)
    val standaloneIntFareRegex = Regex("""^\$\s*(\d{2,4})\s*(?:mxn)?$""", RegexOption.IGNORE_CASE)

    // Pass 1: Prefer standalone fare lines (e.g. "88.60" or "$88.60") inside the card
    for (line in lines) {
      if (isCardNonFareLine(line)) continue
      val match = standaloneDecimalFareRegex.find(line) ?: standaloneIntFareRegex.find(line)
      if (match != null) {
        val amount = match.groupValues[1].replace(",", ".").toDoubleOrNull()
        if (amount != null && amount >= 8.0) {
          return amount
        }
      }
    }

    // Pass 2: Regex configured with $ sign (ignoring breakdown and rating/trips lines)
    if (explicitDollarRegex != null) {
      for (line in lines) {
        if (isCardNonFareLine(line)) continue
        val match = explicitDollarRegex.find(line)
        if (match != null) {
          val rawNum = match.groupValues.getOrNull(1) ?: match.value
          val amount = rawNum.replace(",", ".").toDoubleOrNull()
          if (amount != null && amount > 0.0) {
            return amount
          }
        }
      }
    }

    return null
  }

  private fun findAddressAfterLine(
    lines: List<String>,
    startIndex: Int
  ): String? {
    val parts = mutableListOf<String>()
    for (i in (startIndex + 1) until minOf(lines.size, startIndex + 4)) {
      val candidate = lines[i]
      val lower = candidate.lowercase()
      if (legRegex.containsMatchIn(candidate)) break
      if (acceptRegex.containsMatchIn(candidate) || lower == "rechazar" || lower == "ver más") break
      if (cardHeaderRegex.matches(candidate)) break
      if (candidate.startsWith("$")) continue
      if (Regex("""^\d+(?:[.,]\d+)?x$""", RegexOption.IGNORE_CASE).matches(candidate)) continue
      if (ratingTripsRegex.containsMatchIn(candidate)) continue
      if (riskZoneRegex.matches(candidate)) continue
      val cleaned = cleanAddress(candidate)
      if (cleaned.length >= 3) {
        parts += cleaned
        if (parts.size >= 2) break
      }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
  }

  private fun cleanAddress(raw: String): String {
    return raw
      .replace(riskZoneRegex, "")
      .replace(Regex("""^[·•\-|,\s]+|[·•\-|,\s]+$"""), "")
      .replace(Regex("""\s+"""), " ")
      .trim()
  }

  private fun extractLabeledAmount(text: String, pattern: String): Double? {
    return runCatching {
      val regex = Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
      val match = regex.find(text) ?: return null
      match.groupValues.getOrNull(1)?.replace(",", ".")?.toDoubleOrNull()
    }.getOrNull()
  }

  private fun extractDouble(text: String, pattern: String): Double? {
    return runCatching {
      val regex = Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
      val match = regex.find(text) ?: return null
      val group = match.groupValues.getOrNull(1) ?: match.value
      group.replace(",", ".").toDoubleOrNull()
    }.getOrNull()
  }

  private fun extractInt(text: String, pattern: String): Int? {
    return runCatching {
      val regex = Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
      val match = regex.find(text) ?: return null
      val group = match.groupValues.getOrNull(1) ?: match.value
      group.toIntOrNull()
    }.getOrNull()
  }

  private fun extractString(text: String, pattern: String): String? {
    return runCatching {
      val regex = Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
      val match = regex.find(text) ?: return null
      match.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()
  }

  private fun normalizeAddress(addr: String?): String {
    return addr?.trim()?.lowercase()?.replace(Regex("\\s+"), " ").orEmpty()
  }

  private data class LegMatch(
    val lineIndex: Int,
    val minutes: Int,
    val km: Double,
    val address: String?
  )
}
