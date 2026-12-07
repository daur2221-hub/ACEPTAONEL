package com.example.data.repository

import com.example.data.local.DaySummaryDao
import com.example.data.local.DaySummaryEntity
import com.example.data.local.OfferDao
import com.example.data.local.OfferEntity
import com.example.data.local.SettingsStore
import com.example.domain.engine.DecisionEngine
import com.example.domain.engine.OfferParseResult
import com.example.domain.engine.OfferParser
import com.example.BuildConfig
import com.example.domain.model.DecisionContext
import com.example.domain.model.DecisionResult
import com.example.domain.model.DriverDecision
import com.example.domain.model.DriverProfile
import com.example.domain.model.OfferInput
import com.example.domain.model.RealSpeedStats
import com.example.domain.model.RegexConfig
import com.example.domain.model.RuleConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class ShiftRepository(
  private val daySummaryDao: DaySummaryDao,
  private val offerDao: OfferDao,
  private val settingsStore: SettingsStore,
  private val decisionEngine: DecisionEngine = DecisionEngine(),
  private val offerParser: OfferParser = OfferParser()
) {
  val driverProfileFlow: Flow<DriverProfile> = settingsStore.driverProfileFlow
  val ruleConfigFlow: Flow<RuleConfig> = settingsStore.ruleConfigFlow
  val regexConfigFlow: Flow<RegexConfig> = settingsStore.regexConfigFlow
  val allDaysFlow: Flow<List<DaySummaryEntity>> = daySummaryDao.observeAllDays()

  val realSpeedStatsFlow: Flow<RealSpeedStats> = allDaysFlow.map { days ->
    val validDays = days.filter { it.tripsCount > 0 && it.realKm > 0.0 && it.durationMinutes > 0 }
    val totalKm = validDays.sumOf { it.realKm }
    val totalHours = validDays.sumOf { it.durationMinutes } / 60.0
    val totalTrips = validDays.sumOf { it.tripsCount }
    val speedKmh = if (totalKm > 0.0 && totalHours >= 0.25) totalKm / totalHours else null
    RealSpeedStats(
      measuredSpeedKmh = speedKmh,
      totalRealKm = totalKm,
      totalOnlineHours = totalHours,
      totalTrips = totalTrips
    )
  }

  fun todayIso(): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
  }

  fun observeTodaySummary(): Flow<DaySummaryEntity?> = daySummaryDao.observeDay(todayIso())

  fun observeTodayOffers(): Flow<List<OfferEntity>> = offerDao.observeOffersForDay(todayIso())

  fun observeOffersForDay(dateIso: String): Flow<List<OfferEntity>> = offerDao.observeOffersForDay(dateIso)

  fun observeOfferDates(): Flow<List<String>> = offerDao.observeOfferDates()

  fun observeAllOffers(): Flow<List<OfferEntity>> = offerDao.observeRecentOffers()

  suspend fun saveOnboardingAndRules(profile: DriverProfile, rules: RuleConfig) {
    settingsStore.saveProfile(profile.copy(onboardingCompleted = true))
    settingsStore.saveRuleConfig(rules.copy(costPerKmMxn = profile.estimatedCostPerKm))
  }

  suspend fun saveProfile(profile: DriverProfile) {
    settingsStore.saveProfile(profile)
    val currentRules = settingsStore.ruleConfigFlow.first()
    settingsStore.saveRuleConfig(currentRules.copy(costPerKmMxn = profile.estimatedCostPerKm))
  }

  suspend fun saveRules(rules: RuleConfig) {
    val profile = settingsStore.driverProfileFlow.first()
    settingsStore.saveRuleConfig(rules.copy(costPerKmMxn = profile.estimatedCostPerKm))
  }

  suspend fun saveRegexConfig(config: RegexConfig) {
    settingsStore.saveRegexConfig(config)
  }

  suspend fun ensureTodayDayExists(): DaySummaryEntity {
    val date = todayIso()
    val existing = daySummaryDao.getDay(date)
    if (existing != null) return existing
    val profile = settingsStore.driverProfileFlow.first()
    val created = DaySummaryEntity(
      dateIso = date,
      configuredKmPerLiter = profile.kmPerLiter,
      configuredCostPerKmMxn = profile.estimatedCostPerKm,
      dailyNetGoalMxn = profile.dailyNetGoalMxn,
      dailyWorkHoursGoal = profile.dailyWorkHours
    )
    daySummaryDao.upsertDay(created)
    return created
  }

  suspend fun startShift(): DaySummaryEntity {
    val profile = settingsStore.driverProfileFlow.first()
    val day = ensureTodayDayExists()
    val updated = day.copy(
      configuredKmPerLiter = profile.kmPerLiter,
      configuredCostPerKmMxn = profile.estimatedCostPerKm,
      dailyNetGoalMxn = profile.dailyNetGoalMxn,
      dailyWorkHoursGoal = profile.dailyWorkHours,
      shiftActive = true,
      shiftStartedAtMillis = day.shiftStartedAtMillis ?: System.currentTimeMillis()
    )
    daySummaryDao.upsertDay(updated)
    return updated
  }

  suspend fun stopShift(): DaySummaryEntity {
    val day = ensureTodayDayExists()
    val elapsedMinutes = day.shiftStartedAtMillis?.let { start ->
      val deltaMin = ((System.currentTimeMillis() - start) / 60_000L).toInt().coerceAtLeast(0)
      day.durationMinutes + deltaMin
    } ?: day.durationMinutes
    val updated = day.copy(
      durationMinutes = elapsedMinutes,
      shiftActive = false,
      shiftStartedAtMillis = null
    )
    daySummaryDao.upsertDay(updated)
    return updated
  }

  suspend fun computeCurrentRejectionStreak(dateIso: String = todayIso()): Int {
    val recent = offerDao.getRecentOffersForDay(dateIso)
    var streak = 0
    for (offer in recent) {
      when (offer.driverDecisionName) {
        DriverDecision.REJECTED.name -> streak++
        DriverDecision.ACCEPTED.name -> break
        else -> continue
      }
    }
    return streak
  }

  fun isDiDiOfferVisible(rawText: String, orangeAcceptDetected: Boolean = false): Boolean =
    offerParser.isDiDiOfferVisible(rawText, orangeAcceptDetected)

  fun isOnActiveTripScreen(rawText: String): Boolean =
    offerParser.isOnActiveTripScreen(rawText)

  fun isIdleSearchingMap(rawText: String): Boolean =
    offerParser.isIdleSearchingMap(rawText)

  fun offerFingerprint(offer: OfferInput): String = offerParser.offerFingerprint(offer)

  suspend fun parseRawOfferText(
    rawText: String,
    orangeAcceptDetected: Boolean = false
  ): OfferParseResult {
    val regex = settingsStore.regexConfigFlow.first()
    return offerParser.parse(rawText, regex, orangeAcceptDetected)
  }

  suspend fun updateLastOtaCheckMillis(timestampMillis: Long) {
    settingsStore.updateLastOtaCheckMillis(timestampMillis)
  }

  private val recordOfferMutex = Mutex()
  private val decisionMutex = Mutex()

  // Tracks single unconfirmed suspicious low-distance reads: dedupKey -> (firstReadKm, count)
  private val pendingLowDistanceReads = mutableMapOf<String, Pair<Double, Int>>()

  suspend fun evaluateAndRecordOffer(
    offer: OfferInput,
    sourceMethod: String,
    initialDecision: DriverDecision = DriverDecision.PENDING
  ): Pair<Long, DecisionResult> = recordOfferMutex.withLock {
    val now = System.currentTimeMillis()
    val day = ensureTodayDayExists()
    val rules = settingsStore.ruleConfigFlow.first()
    val streak = computeCurrentRejectionStreak(day.dateIso)
    val context = DecisionContext(
      currentRejectionStreak = streak,
      todayHourlyRateMxn = if (day.durationMinutes > 0) day.hourlyNetMxn else null
    )

    // Deduplicate against recent offers in the active offer window (90s): 1 offer = 1 record
    val recentOffers = offerDao.getRecentOffersForDay(day.dateIso)
    val existing = if (initialDecision == DriverDecision.PENDING) {
      recentOffers.firstOrNull { candidate ->
        (now - candidate.timestampMillis) <= OFFER_DEDUP_WINDOW_MS &&
          isSameOffer(candidate, offer, now)
      }
    } else {
      null
    }

    val mergedOffer = if (existing != null) mergeOffers(existing, offer) else offer
    val dedupKey = buildConfirmationKey(day.dateIso, mergedOffer)
    val result = evaluateWithConfirmation(dedupKey, mergedOffer, rules, context)

    if (existing != null) {
      val updatedEntity = existing.copy(
        fareMxn = mergedOffer.fareMxn,
        tripKm = mergedOffer.tripKm,
        pickupMinutes = mergedOffer.pickupMinutes,
        pickupKm = mergedOffer.pickupKm,
        tripMinutes = mergedOffer.tripMinutes,
        pickupAddress = mergedOffer.pickupAddress,
        destinationZone = mergedOffer.destinationZone,
        isRiskZone = mergedOffer.isRiskZone,
        surgeMultiplier = mergedOffer.surgeMultiplier ?: existing.surgeMultiplier,
        verdictName = result.verdict.name,
        reason = result.reason,
        estimatedProfitMxn = result.estimatedProfitMxn,
        effectivePerKmMxn = result.effectivePerKmMxn,
        sourceMethod = sourceMethod,
        appVersion = "v${BuildConfig.VERSION_NAME}",
        rawText = offer.rawText.ifBlank { existing.rawText }
      )
      offerDao.updateOffer(updatedEntity)
      return@withLock existing.id to result
    }

    val offerId = offerDao.insertOffer(
      OfferEntity(
        dateIso = day.dateIso,
        timestampMillis = now,
        fareMxn = mergedOffer.fareMxn,
        tripKm = mergedOffer.tripKm,
        pickupMinutes = mergedOffer.pickupMinutes,
        pickupKm = mergedOffer.pickupKm,
        tripMinutes = mergedOffer.tripMinutes,
        pickupAddress = mergedOffer.pickupAddress,
        destinationZone = mergedOffer.destinationZone,
        isRiskZone = mergedOffer.isRiskZone,
        surgeMultiplier = mergedOffer.surgeMultiplier,
        verdictName = result.verdict.name,
        reason = result.reason,
        estimatedProfitMxn = result.estimatedProfitMxn,
        effectivePerKmMxn = result.effectivePerKmMxn,
        driverDecisionName = initialDecision.name,
        sourceMethod = sourceMethod,
        appVersion = "v${BuildConfig.VERSION_NAME}",
        rawText = mergedOffer.rawText
      )
    )

    if (initialDecision == DriverDecision.ACCEPTED) {
      applyAcceptedOfferToDay(day, mergedOffer, rules.costPerKmMxn)
    }

    return@withLock offerId to result
  }

  private fun evaluateWithConfirmation(
    key: String,
    offer: OfferInput,
    rules: RuleConfig,
    context: DecisionContext
  ): DecisionResult {
    if (offer.tripKm <= 0.0) {
      return decisionEngine.evaluate(offer, rules, context)
    }
    val suspicious = isSuspiciousLowDistance(offer)
    if (!suspicious) {
      pendingLowDistanceReads.remove(key)
      return decisionEngine.evaluate(offer, rules, context)
    }

    val previous = pendingLowDistanceReads[key]
    val isConfirmedBySecondRead = previous != null && abs(previous.first - offer.tripKm) <= 0.15 && previous.second >= 1
    return if (isConfirmedBySecondRead) {
      pendingLowDistanceReads.remove(key)
      decisionEngine.evaluate(offer, rules, context)
    } else {
      pendingLowDistanceReads[key] = offer.tripKm to 1
      DecisionResult(
        verdict = com.example.domain.model.Verdict.PENDIENTE,
        reason = "Confirmando distancia (${String.format(Locale.US, "%.1f", offer.tripKm)} km)...",
        estimatedProfitMxn = null,
        effectivePerKmMxn = null,
        effectiveHourlyMxn = null,
        evaluatedRules = emptyList()
      )
    }
  }

  private fun isSuspiciousLowDistance(offer: OfferInput): Boolean {
    if (offer.tripKm <= 0.0) return false
    val impliedKmh = offer.tripMinutes?.takeIf { it >= 8 }?.let { min ->
      offer.tripKm / (min / 60.0)
    }
    if (impliedKmh != null && impliedKmh < 10.0) return true
    if (offer.fareMxn >= 40.0 && offer.tripKm < 2.0) return true
    return false
  }

  private fun mergeOffers(existing: OfferEntity, incoming: OfferInput): OfferInput {
    val existingWasPartialOrMisread = existing.tripKm <= 0.0 ||
      existing.verdictName == com.example.domain.model.Verdict.PENDIENTE.name ||
      (existing.pickupKm == null && incoming.pickupKm != null && incoming.tripKm > 0.0)
    val bestTripKm = when {
      incoming.tripKm <= 0.0 -> existing.tripKm
      existing.tripKm >= 2.0 && incoming.tripKm < 2.0 && isSuspiciousLowDistance(incoming) -> existing.tripKm
      else -> incoming.tripKm
    }
    val bestPickupMin = if (existingWasPartialOrMisread && incoming.tripKm > 0.0) {
      incoming.pickupMinutes ?: existing.pickupMinutes
    } else {
      incoming.pickupMinutes ?: existing.pickupMinutes
    }
    val bestPickupKm = if (existingWasPartialOrMisread && incoming.tripKm > 0.0) {
      incoming.pickupKm ?: existing.pickupKm
    } else {
      incoming.pickupKm ?: existing.pickupKm
    }
    val bestTripMin = if (existingWasPartialOrMisread && incoming.tripKm > 0.0) {
      incoming.tripMinutes ?: existing.tripMinutes
    } else {
      incoming.tripMinutes ?: existing.tripMinutes
    }
    val bestPickupAddr = pickBetterAddress(
      existingAddr = existing.pickupAddress,
      incomingAddr = incoming.pickupAddress,
      preferIncoming = existingWasPartialOrMisread && incoming.tripKm > 0.0
    )
    val bestDestAddr = pickBetterAddress(
      existingAddr = existing.destinationZone,
      incomingAddr = incoming.destinationZone,
      preferIncoming = existingWasPartialOrMisread && incoming.tripKm > 0.0
    )
    return OfferInput(
      fareMxn = incoming.fareMxn,
      tripKm = bestTripKm,
      pickupMinutes = bestPickupMin,
      pickupKm = bestPickupKm,
      tripMinutes = bestTripMin,
      pickupAddress = bestPickupAddr,
      destinationZone = bestDestAddr,
      isRiskZone = existing.isRiskZone || incoming.isRiskZone,
      surgeMultiplier = incoming.surgeMultiplier ?: existing.surgeMultiplier,
      additionalMxn = incoming.additionalMxn,
      dynamicBaseMxn = incoming.dynamicBaseMxn,
      rawText = incoming.rawText.ifBlank { existing.rawText }
    )
  }

  private fun pickBetterAddress(
    existingAddr: String?,
    incomingAddr: String?,
    preferIncoming: Boolean
  ): String? {
    val incClean = incomingAddr?.trim()?.takeIf { it.isNotBlank() }
    val extClean = existingAddr?.trim()?.takeIf { it.isNotBlank() }
    if (incClean == null) return extClean
    if (extClean == null) return incClean
    if (preferIncoming) return incClean
    return if (incClean.length >= extClean.length - 3) incClean else extClean
  }

  private fun isSameOffer(existing: OfferEntity, incoming: OfferInput, now: Long): Boolean {
    val sameFare = abs(existing.fareMxn - incoming.fareMxn) < 0.01
    if (!sameFare) return false

    val ageMs = now - existing.timestampMillis
    if (existing.verdictName == com.example.domain.model.Verdict.PENDIENTE.name && ageMs <= 60_000L) {
      return true
    }

    val existingPickup = normalizeText(existing.pickupAddress)
    val incomingPickup = normalizeText(incoming.pickupAddress)
    val existingDest = normalizeText(existing.destinationZone)
    val incomingDest = normalizeText(incoming.destinationZone)

    val pickupCompatible = addressesCompatible(existingPickup, incomingPickup)
    val destCompatible = addressesCompatible(existingDest, incomingDest)
    if (pickupCompatible && destCompatible) return true

    // Handle swapped pickup/destination when Frame 1 missed a meter-unit pickup leg
    val swappedMatch = (existingPickup.isNotEmpty() && addressesCompatible(existingPickup, incomingDest)) ||
      (existingDest.isNotEmpty() && addressesCompatible(existingDest, incomingPickup))
    if (swappedMatch) return true

    // Inside active 45s countdown window, allow minor leg-time match or incomplete trip distance to merge
    if (ageMs <= ACTIVE_COUNTDOWN_WINDOW_MS) {
      if (existing.tripKm <= 0.0 || incoming.tripKm <= 0.0) return true
      val pickupMinClose = existing.pickupMinutes != null &&
        incoming.pickupMinutes != null &&
        abs(existing.pickupMinutes - incoming.pickupMinutes) <= 1
      val tripMinClose = existing.tripMinutes != null &&
        incoming.tripMinutes != null &&
        abs(existing.tripMinutes - incoming.tripMinutes) <= 1
      if (pickupMinClose && tripMinClose) return true
    }

    return false
  }

  private fun addressesCompatible(a: String, b: String): Boolean {
    if (a.isEmpty() || b.isEmpty()) return true
    if (a == b || a.contains(b) || b.contains(a)) return true
    val tokensA = meaningfulTokens(a)
    val tokensB = meaningfulTokens(b)
    if (tokensA.isEmpty() || tokensB.isEmpty()) return true

    var fuzzyMatches = 0
    for (tA in tokensA) {
      if (tokensB.any { tB -> tokensFuzzyEqual(tA, tB) }) {
        fuzzyMatches++
      }
    }
    if (fuzzyMatches == 0) return false
    val minSize = minOf(tokensA.size, tokensB.size).coerceAtLeast(1)
    return fuzzyMatches.toDouble() / minSize.toDouble() >= 0.4
  }

  private fun meaningfulTokens(normalized: String): Set<String> {
    return normalized.split(' ')
      .filter { it.length >= 3 && it !in ADDRESS_STOP_WORDS }
      .toSet()
  }

  private fun tokensFuzzyEqual(a: String, b: String): Boolean {
    if (a == b) return true
    val minLen = minOf(a.length, b.length)
    if (minLen >= 4 && (a.startsWith(b) || b.startsWith(a))) return true
    val maxDist = when {
      minLen >= 7 -> 2
      minLen >= 4 -> 1
      else -> 0
    }
    if (maxDist == 0) return false
    return levenshteinDistance(a, b) <= maxDist
  }

  private fun levenshteinDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    val prev = IntArray(b.length + 1) { it }
    val curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
      curr[0] = i
      for (j in 1..b.length) {
        val cost = if (a[i - 1] == b[j - 1]) 0 else 1
        curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
      }
      for (j in prev.indices) prev[j] = curr[j]
    }
    return prev[b.length]
  }

  private fun buildConfirmationKey(dateIso: String, offer: OfferInput): String {
    val fareKey = String.format(Locale.US, "%.2f", offer.fareMxn)
    return "$dateIso|$fareKey"
  }

  private fun normalizeText(value: String?): String {
    if (value.isNullOrBlank()) return ""
    val decomposed = java.text.Normalizer.normalize(value.trim().lowercase(), java.text.Normalizer.Form.NFD)
    return decomposed
      .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
      .replace(Regex("[^a-z0-9 ]"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
  }

  companion object {
    private const val OFFER_DEDUP_WINDOW_MS = 90_000L
    private const val ACTIVE_COUNTDOWN_WINDOW_MS = 45_000L
    private val ADDRESS_STOP_WORDS = setOf(
      "col", "colonia", "calle", "av", "avenida", "blvd", "boulevard", "calz", "calzada",
      "sn", "san", "sta", "santa", "de", "del", "la", "el", "los", "las", "no", "num",
      "mz", "lt", "fracc", "estado", "mexico", "edomex", "cdmx", "cp"
    )
  }

  suspend fun recordDriverDecision(offerId: Long, decision: DriverDecision): Boolean = decisionMutex.withLock {
    val offer = offerDao.getOfferById(offerId) ?: return@withLock false
    val previousDecision = runCatching { DriverDecision.valueOf(offer.driverDecisionName) }
      .getOrDefault(DriverDecision.PENDING)
    if (previousDecision == decision) return@withLock false

    offerDao.updateDecision(offerId, decision.name)
    val day = daySummaryDao.getDay(offer.dateIso) ?: return@withLock true
    val profile = settingsStore.driverProfileFlow.first()
    val costPerKm = profile.estimatedCostPerKm
    val totalKm = offer.tripKm + (offer.pickupKm ?: 0.0)
    val estDuration = (offer.tripMinutes ?: ((offer.tripKm * 3.0).toInt().coerceAtLeast(8))) +
      (offer.pickupMinutes ?: 3)

    if (decision == DriverDecision.ACCEPTED && previousDecision != DriverDecision.ACCEPTED) {
      val estGas = totalKm * costPerKm
      val estLiters = if (profile.gasPricePerLiterMxn > 0) estGas / profile.gasPricePerLiterMxn else 0.0
      daySummaryDao.upsertDay(
        day.copy(
          grossMxn = day.grossMxn + offer.fareMxn,
          cashMxn = day.cashMxn + (offer.fareMxn * 0.45),
          cardMxn = day.cardMxn + (offer.fareMxn * 0.55),
          tripsCount = day.tripsCount + 1,
          realKm = day.realKm + totalKm,
          gasSpentMxn = day.gasSpentMxn + estGas,
          gasLitersUsed = day.gasLitersUsed + estLiters,
          durationMinutes = if (day.shiftActive) day.durationMinutes else day.durationMinutes + estDuration
        )
      )
    } else if (previousDecision == DriverDecision.ACCEPTED && decision != DriverDecision.ACCEPTED) {
      val estGas = totalKm * costPerKm
      val estLiters = if (profile.gasPricePerLiterMxn > 0) estGas / profile.gasPricePerLiterMxn else 0.0
      daySummaryDao.upsertDay(
        day.copy(
          grossMxn = (day.grossMxn - offer.fareMxn).coerceAtLeast(0.0),
          cashMxn = (day.cashMxn - (offer.fareMxn * 0.45)).coerceAtLeast(0.0),
          cardMxn = (day.cardMxn - (offer.fareMxn * 0.55)).coerceAtLeast(0.0),
          tripsCount = (day.tripsCount - 1).coerceAtLeast(0),
          realKm = (day.realKm - totalKm).coerceAtLeast(0.0),
          gasSpentMxn = (day.gasSpentMxn - estGas).coerceAtLeast(0.0),
          gasLitersUsed = (day.gasLitersUsed - estLiters).coerceAtLeast(0.0),
          durationMinutes = if (day.shiftActive) {
            day.durationMinutes
          } else {
            (day.durationMinutes - estDuration).coerceAtLeast(0)
          }
        )
      )
    }
    return@withLock true
  }

  private suspend fun applyAcceptedOfferToDay(day: DaySummaryEntity, offer: OfferInput, costPerKm: Double) {
    val profile = settingsStore.driverProfileFlow.first()
    val totalKm = offer.tripKm + (offer.pickupKm ?: 0.0)
    val estGas = totalKm * costPerKm
    val estLiters = if (profile.gasPricePerLiterMxn > 0) estGas / profile.gasPricePerLiterMxn else 0.0
    daySummaryDao.upsertDay(
      day.copy(
        grossMxn = day.grossMxn + offer.fareMxn,
        cashMxn = day.cashMxn + (offer.fareMxn * 0.45),
        cardMxn = day.cardMxn + (offer.fareMxn * 0.55),
        tripsCount = day.tripsCount + 1,
        realKm = day.realKm + totalKm,
        gasSpentMxn = day.gasSpentMxn + estGas,
        gasLitersUsed = day.gasLitersUsed + estLiters
      )
    )
  }

  suspend fun updateDaySummaryManual(updatedDay: DaySummaryEntity) {
    daySummaryDao.upsertDay(updatedDay)
  }
}
