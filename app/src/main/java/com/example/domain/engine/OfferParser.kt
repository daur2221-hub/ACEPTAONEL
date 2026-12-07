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
 * Handles:
 * - Split OCR leg lines ("28 min\n(10.2 km)")
 * - Leading '1' OCR drops/substitutions in two-digit km ("|0.2 km", "l1.6 km", "I0.2 km", "1 0.2 km")
 * - Single-leg fallback when pickup leg matches and trip leg omits "min" ("10.2 km")
 * - Ignores top-of-screen map text ("Rechazo permitido", "$239.81", map surge "1.2X", ratings "5.00 · 10 viajes")
 */
class OfferParser {

  private val cardHeaderRegex = Regex(
    """\b(?:DiDi\s+)?(?:Moto|Express|Taxi)\b""",
    RegexOption.IGNORE_CASE
  )
  private val acceptRegex = Regex("""\bAceptar\b""", RegexOption.IGNORE_CASE)
  private val activeTripControlRegex = Regex(
    """\b(?:Finalizar\s+viaje|Iniciar\s+viaje|Desliza\s+para\s+(?:finalizar|iniciar|completar)|Llegu[eé]\s+al\s+punto|En\s+viaje|Viaje\s+en\s+curso|Completar\s+viaje|Ir\s+a\s+recoger|Pasajero\s+a\s+bordo|Llamar\s+al\s+pasajero)\b""",
    RegexOption.IGNORE_CASE
  )
  private val stackedOfferHintRegex = Regex(
    """\b(?:siguiente\s+viaje|nuevo\s+pedido\s+en\s+ruta|viaje\s+encadenado)\b""",
    RegexOption.IGNORE_CASE
  )
  private val idleMapRegex = Regex(
    """\b(?:Buscando\s+pedidos|Desconectado|Conectarse|Conectarte)\b""",
    RegexOption.IGNORE_CASE
  )
  private val riskZoneRegex = Regex("""\bzona\s+(?:de\s+)?riesgo\b""", RegexOption.IGNORE_CASE)
  private val ratingTripsRegex = Regex("""\bviajes?\b|[★☆]""", RegexOption.IGNORE_CASE)
  private val ownOverlayNoiseRegex = Regex(
    """^(?:ACEPTA|M[AÁ]S\s+O\s+MENOS|NEL|PENDIENTE|SIN\s+REGLA|Acepta\s+o\s+Nel|Capturando|Leyendo|Detenido)$|^(?:Gan\.|Racha\s+\d+|Confirmando\s+distancia|No\s+se\s+pudo\s+leer\s+la\s+distancia|En\s+espera\s+de\s+oferta|Sin\s+reglas\s+activas)""",
    RegexOption.IGNORE_CASE
  )
  private val legRegex = Regex(
    """\b(\d{1,3})\s*min\b(?:\s*[\(\[·•\-|,/y:]\s*|\s+)(\d{1,4}(?:[.,]\d{1,2})?)\s*(km|m)\b[\)\]]?""",
    RegexOption.IGNORE_CASE
  )
  private val standaloneKmRegex = Regex(
    """[\(\[]?\s*(\d{1,3}(?:[.,]\d{1,2})?)\s*km\b[\)\]]?""",
    RegexOption.IGNORE_CASE
  )

  fun isOnActiveTripScreen(rawText: String): Boolean {
    if (rawText.isBlank()) return false
    val cleanedRaw = rawText.lines()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !isOwnOverlayLine(it) }
      .joinToString("\n")
    return activeTripControlRegex.containsMatchIn(cleanedRaw) ||
      stackedOfferHintRegex.containsMatchIn(cleanedRaw)
  }

  fun isIdleSearchingMap(rawText: String): Boolean {
    if (rawText.isBlank()) return false
    val cleanedRaw = rawText.lines()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !isOwnOverlayLine(it) }
      .joinToString("\n")
    return idleMapRegex.containsMatchIn(cleanedRaw) && !activeTripControlRegex.containsMatchIn(cleanedRaw)
  }

  fun isDiDiOfferVisible(rawText: String, orangeAcceptDetected: Boolean = false): Boolean {
    if (rawText.isBlank()) return false
    val filteredLines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() && !isOwnOverlayLine(it) }
    if (filteredLines.isEmpty()) return false
    val cleanedRaw = filteredLines.joinToString("\n")
    val hasHeader = cardHeaderRegex.containsMatchIn(cleanedRaw)
    val hasAcceptText = acceptRegex.containsMatchIn(cleanedRaw)
    val onTripScreen = activeTripControlRegex.containsMatchIn(cleanedRaw)

    // Never confuse DiDi's active trip controls ("Finalizar viaje" orange button + ETA/fare) with an incoming offer
    if (onTripScreen && !hasAcceptText && !hasHeader) {
      return false
    }

    val hasAccept = hasAcceptText || (orangeAcceptDetected && !onTripScreen)
    if (hasHeader && hasAccept) return true
    val normalized = normalizeLegLines(filteredLines).joinToString("\n")
    val hasLeg = legRegex.containsMatchIn(normalized)
    val hasFareLike = Regex("""\$?\s*\d{2,4}(?:[.,]\d{2})\b""").containsMatchIn(cleanedRaw)
    return (hasHeader || hasAcceptText) && hasLeg && hasFareLike
  }

  /**
   * Stable dedup fingerprint based on fare + normalized pickup + normalized destination + risk zone
   * (tripKm is excluded from the fingerprint key so corrected re-reads update the same offer).
   */
  fun offerFingerprint(offer: OfferInput): String {
    val fareKey = String.format(java.util.Locale.US, "%.2f", offer.fareMxn)
    val pickupKey = normalizeAddress(offer.pickupAddress)
    val destKey = normalizeAddress(offer.destinationZone)
    return "$fareKey|$pickupKey|$destKey|${offer.isRiskZone}"
  }

  fun parse(
    rawText: String,
    config: RegexConfig = RegexConfig(),
    orangeAcceptDetected: Boolean = false
  ): OfferParseResult {
    if (rawText.isBlank()) {
      return OfferParseResult.Failure(reason = "No se detectó texto en pantalla", rawText = rawText)
    }

    val allLines = rawText.lines()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !isOwnOverlayLine(it) }
    val cardLines = normalizeLegLines(extractBottomCardLines(allLines))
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
        val minutes = match.groupValues[1].toIntOrNull()?.takeIf { it in 1..240 }
        val rawDist = match.groupValues[2].replace(",", ".").toDoubleOrNull()
        val unit = match.groupValues[3].lowercase()
        val km = when {
          rawDist == null -> null
          unit == "m" && rawDist in 1.0..15_000.0 -> rawDist / 1000.0
          unit == "km" && rawDist > 0.0 && rawDist <= 150.0 -> rawDist
          else -> null
        }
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
    var tripLeg = legMatches.getOrNull(1)

    // Rescue second leg if pickup matched cleanly and destination line dropped "min" (only "10.2 km")
    if (tripLeg == null && pickupLeg != null) {
      for (idx in (pickupLeg.lineIndex + 1) until cardLines.size) {
        val kmMatch = standaloneKmRegex.find(cardLines[idx])
        if (kmMatch != null) {
          val rescuedKm = kmMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
            ?.takeIf { it > 0.0 && it <= 150.0 }
          if (rescuedKm != null) {
            val destAddr = findAddressAfterLine(cardLines, idx)
            val fallbackTripMin = extractInt(cardLines[idx], """\b(\d{1,3})\s*min\b""")
              ?.takeIf { it in 1..240 }
            tripLeg = LegMatch(
              lineIndex = idx,
              minutes = fallbackTripMin ?: 0,
              km = rescuedKm,
              address = destAddr
            )
            break
          }
        }
      }
    }

    val pickupMinutes = (pickupLeg?.minutes ?: extractInt(cardText, config.pickupMinutesPattern))
      ?.takeIf { it in 1..90 }
    val pickupKm = pickupLeg?.km
      ?: extractDouble(cardText, config.pickupKmPattern)
    val tripMinutes = (tripLeg?.minutes?.takeIf { it > 0 } ?: extractInt(cardText, config.tripMinutesPattern))
      ?.takeIf { it in 1..240 }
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

    return OfferParseResult.Success(
      OfferInput(
        fareMxn = fare,
        tripKm = (tripKm ?: 0.0).coerceAtLeast(0.0),
        pickupMinutes = pickupMinutes,
        pickupKm = pickupKm?.takeIf { it >= 0.0 },
        tripMinutes = tripMinutes,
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
   * Merges split OCR lines like "28 min" + "(10.2 km)" and fixes OCR drops/substitutions
   * of leading '1' in two-digit km distances ("|0.2 km" -> "10.2 km", "l1.6 km" -> "11.6 km", "1 0.2 km" -> "10.2 km").
   */
  private fun normalizeLegLines(lines: List<String>): List<String> {
    if (lines.isEmpty()) return emptyList()
    val merged = mutableListOf<String>()
    var i = 0
    val minOnlyTail = Regex(""".*\b\d{1,3}\s*min(?:\s*[\(\[·•\-|,/y:])?\s*$""", RegexOption.IGNORE_CASE)
    val kmOnlyHead = Regex("""^[\(\[·•\-|,/]?\s*[Il|]?\d{1,4}(?:[.,]\d{1,2})?\s*(?:km|m)\b.*""", RegexOption.IGNORE_CASE)

    while (i < lines.size) {
      val current = lines[i]
      val next = lines.getOrNull(i + 1)
      val combined = if (next != null && minOnlyTail.matches(current) && kmOnlyHead.matches(next)) {
        i += 2
        "$current $next"
      } else {
        i += 1
        current
      }
      merged += repairOcrDistanceDigits(combined)
    }
    return merged
  }

  private fun repairOcrDistanceDigits(line: String): String {
    var repaired = line
    // Fix glued I / l / | right before a decimal distance (e.g. "|0.2 km", "(l1.6 km)", "I0.2 km")
    repaired = repaired.replace(
      Regex("""(?<=[\s(\[·•,\-/])([Il|])(?=\d[.,]\d{1,2}\s*km\b)""", RegexOption.IGNORE_CASE),
      "1"
    )
    // Fix spaced single '1' before 0.x or 1.x km after "min" (e.g. "28 min · 1 0.2 km" -> "28 min · 10.2 km")
    repaired = repaired.replace(
      Regex("""(\bmin\b[^0-9\n]*?)\b1\s+([01][.,]\d{1,2}\s*km\b)""", RegexOption.IGNORE_CASE),
      "$11$2"
    )
    return repaired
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
      .filterNot { isGlobalMapNoise(it) || isOwnOverlayLine(it) }
  }

  private fun isOwnOverlayLine(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return true
    if (ownOverlayNoiseRegex.containsMatchIn(trimmed)) return true
    if (trimmed.contains("Acepta o Nel", ignoreCase = true)) return true
    return false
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
      if (legRegex.containsMatchIn(candidate) || standaloneKmRegex.matches(candidate)) break
      if (acceptRegex.containsMatchIn(candidate) || lower == "rechazar" || lower == "ver más") break
      if (activeTripControlRegex.containsMatchIn(candidate)) break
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
