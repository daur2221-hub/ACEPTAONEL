package com.example.domain.model

enum class CaptureMethod(val labelEs: String, val subtitleEs: String) {
  AUTOMATIC(
    labelEs = "Automático (Recomendado)",
    subtitleEs = "Inicia compartiendo pantalla con OCR local; usa respaldo solo si falla."
  ),
  SCREEN_SHARING(
    labelEs = "Compartir pantalla",
    subtitleEs = "Usa MediaProjection + OCR local en el dispositivo."
  ),
  ACCESSIBILITY_FALLBACK(
    labelEs = "Lectura de pantalla (solo prueba)",
    subtitleEs = "Respaldo por Accesibilidad solo para APK de prueba privada; no Google Play."
  )
}

enum class CaptureActivityState(val labelEs: String) {
  STOPPED("Detenido"),
  IDLE("Capturando"),
  READING("Leyendo")
}

enum class DriverDecision(val labelEs: String) {
  PENDING("Sin decidir"),
  ACCEPTED("Aceptada"),
  REJECTED("Rechazada")
}

enum class PickupLimitMode(val labelEs: String) {
  KM("Por kilómetros"),
  MINUTES("Por minutos")
}

data class FareBandRule(
  val id: String,
  val name: String,
  val enabled: Boolean = true,
  val minFareMxn: Double,
  val maxFareMxn: Double,
  val minKm: Double? = null,
  val maxKm: Double? = null,
  val maxPickupMinutes: Int? = null,
  val targetVerdict: Verdict = Verdict.ACEPTA
)

data class RegexConfig(
  val farePattern: String = """\$\s*(\d+(?:[.,]\d{1,2})?)""",
  val tripKmPattern: String = """(\d+(?:[.,]\d{1,2})?)\s*km""",
  val pickupMinutesPattern: String = """(?:recoger|llegar|pickup|en)\s*(?:en\s*)?(\d+)\s*min""",
  val pickupKmPattern: String = """recogida\s*(?:a\s*)?(\d+(?:[.,]\d{1,2})?)\s*km""",
  val tripMinutesPattern: String = """(?:viaje|duraci[oó]n|estimado)\s*(?:de\s*)?(\d+)\s*min""",
  val destinationPattern: String = """\b(?:destino|hacia|entrega|colonia|zona)[ \t]*[:\-]?[ \t]+([^\n\r]{3,40})"""
)

data class RuleConfig(
  // Reglas generales
  val minHourlyEnabled: Boolean = true,
  val minHourlyMxn: Double = 88.0,

  val minPerKmEnabled: Boolean = true,
  val minPerKmMxn: Double = 6.0,

  val maxPickupEnabled: Boolean = false,
  val maxPickupMode: PickupLimitMode = PickupLimitMode.KM,
  val maxPickupKm: Double = 3.0,
  val maxPickupMinutes: Int = 7,

  val maxTripTimeEnabled: Boolean = false,
  val maxTripMinutes: Int = 20,

  val minFareEnabled: Boolean = true,
  val minFareMxn: Double = 18.0,

  val minProfitEnabled: Boolean = false,
  val minProfitMxn: Double? = null,

  val maxTripDistanceEnabled: Boolean = false,
  val maxTripDistanceKm: Double? = null,

  // Reglas personales opcionales (OFF por defecto)
  val avoidZoneEnabled: Boolean = false,
  val avoidZones: List<String> = emptyList(),
  val avoidZoneMinKm: Double? = 15.0,

  val fareBandsEnabled: Boolean = false,
  val fareBands: List<FareBandRule> = emptyList(),

  val rejectionStreakEnabled: Boolean = false,
  val maxConsecutiveRejections: Int = 2,
  val streakOverrideMinFareMxn: Double = 35.0,

  // Costo por km calculado de la moto
  val costPerKmMxn: Double = 0.0
)

data class DriverProfile(
  val driverName: String = "",
  val motorcycleMakeModel: String = "",
  val kmPerLiter: Double = 35.0,
  val gasPricePerLiterMxn: Double = 24.5,
  val dailyNetGoalMxn: Double = 700.0,
  val dailyWorkHours: Int = 8,
  val captureMethod: CaptureMethod = CaptureMethod.AUTOMATIC,
  val onboardingCompleted: Boolean = false,
  val adsRemoved: Boolean = false,
  val otaUpdateUrl: String = com.example.ota.OtaChannelDefaults.DEFAULT_OTA_URL,
  val lastOtaCheckMillis: Long = 0L
) {
  val estimatedCostPerKm: Double
    get() = if (kmPerLiter > 0.0) gasPricePerLiterMxn / kmPerLiter else 0.0

  val estimatedHourlyGoal: Double
    get() = if (dailyWorkHours > 0) dailyNetGoalMxn / dailyWorkHours else 88.0
}

data class OfferInput(
  val fareMxn: Double,
  val tripKm: Double,
  val pickupMinutes: Int? = null,
  val pickupKm: Double? = null,
  val tripMinutes: Int? = null,
  val pickupAddress: String? = null,
  val destinationZone: String? = null,
  val isRiskZone: Boolean = false,
  val surgeMultiplier: Double? = null,
  val additionalMxn: Double? = null,
  val dynamicBaseMxn: Double? = null,
  val rawText: String = ""
)

data class DecisionContext(
  val currentRejectionStreak: Int = 0,
  val todayHourlyRateMxn: Double? = null
)

data class RuleEvaluation(
  val ruleName: String,
  val verdict: Verdict,
  val reason: String,
  val isHardRule: Boolean = true
)

data class DecisionResult(
  val verdict: Verdict,
  val reason: String,
  val estimatedProfitMxn: Double?,
  val effectivePerKmMxn: Double?,
  val effectiveHourlyMxn: Double?,
  val evaluatedRules: List<RuleEvaluation>
)

data class RealSpeedStats(
  val measuredSpeedKmh: Double?,
  val totalRealKm: Double,
  val totalOnlineHours: Double,
  val totalTrips: Int
)

object SpeedAndRuleCalculator {
  fun suggestMinPerKm(
    costPerKmMxn: Double,
    netPerHourMxn: Double,
    measuredSpeedKmh: Double?
  ): Double? {
    if (measuredSpeedKmh == null || measuredSpeedKmh <= 0.0) return null
    val raw = costPerKmMxn + (netPerHourMxn / measuredSpeedKmh)
    return kotlin.math.ceil(raw).coerceAtLeast(1.0)
  }
}
