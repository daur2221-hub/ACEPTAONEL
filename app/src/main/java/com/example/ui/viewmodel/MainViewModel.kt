package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AceptaONelApp
import com.example.BuildConfig
import com.example.data.local.DaySummaryEntity
import com.example.data.local.OfferEntity
import com.example.domain.engine.OfferParseResult
import com.example.domain.model.DriverDecision
import com.example.domain.model.DriverProfile
import com.example.domain.model.RealSpeedStats
import com.example.domain.model.RegexConfig
import com.example.domain.model.RuleConfig
import com.example.domain.model.SpeedAndRuleCalculator
import com.example.ota.OtaCheckResult
import com.example.ota.OtaInstallResult
import com.example.ota.OtaUpdateInfo
import com.example.service.OverlayUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class OtaUiState(
  val availableUpdate: OtaUpdateInfo? = null,
  val isChecking: Boolean = false,
  val isDownloading: Boolean = false,
  val downloadProgress: Int? = null,
  val needsInstallPermission: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val dismissedBannerForCode: Int? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val container = (application as AceptaONelApp).container
  private val repository = container.repository
  private val overlayStateHolder = container.overlayStateHolder
  private val billingManager = container.billingManager
  private val otaManager = container.otaManager

  val driverProfile: StateFlow<DriverProfile?> = repository.driverProfileFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val ruleConfig: StateFlow<RuleConfig> = repository.ruleConfigFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RuleConfig())

  val regexConfig: StateFlow<RegexConfig> = repository.regexConfigFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RegexConfig())

  val todaySummary: StateFlow<DaySummaryEntity?> = repository.observeTodaySummary()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val allDays: StateFlow<List<DaySummaryEntity>> = repository.allDaysFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val todayOffers: StateFlow<List<OfferEntity>> = repository.observeTodayOffers()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val todayIso: String
    get() = repository.todayIso()

  private val _selectedHistoryDateIso = MutableStateFlow(repository.todayIso())
  val selectedHistoryDateIso: StateFlow<String> = _selectedHistoryDateIso.asStateFlow()

  val availableHistoryDates: StateFlow<List<String>> = combine(
    repository.observeOfferDates(),
    allDays
  ) { offerDates, daySummaries ->
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val last7Days = (0..6).map { offset ->
      Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }.time.let(fmt::format)
    }
    (last7Days + offerDates + daySummaries.map { it.dateIso })
      .distinct()
      .sortedDescending()
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf(repository.todayIso()))

  @OptIn(ExperimentalCoroutinesApi::class)
  val selectedDayOffers: StateFlow<List<OfferEntity>> = selectedHistoryDateIso
    .flatMapLatest { dateIso -> repository.observeOffersForDay(dateIso) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val realSpeedStats: StateFlow<RealSpeedStats> = repository.realSpeedStatsFlow
    .stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      RealSpeedStats(measuredSpeedKmh = null, totalRealKm = 0.0, totalOnlineHours = 0.0, totalTrips = 0)
    )

  val suggestedMinPerKm: StateFlow<Double?> = combine(
    driverProfile,
    realSpeedStats
  ) { prof, stats ->
    if (prof == null) return@combine null
    SpeedAndRuleCalculator.suggestMinPerKm(
      costPerKmMxn = prof.estimatedCostPerKm,
      netPerHourMxn = prof.estimatedHourlyGoal,
      measuredSpeedKmh = stats.measuredSpeedKmh
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val overlayState: StateFlow<OverlayUiState> = overlayStateHolder.state

  val rejectionStreak: StateFlow<Int> = combine(todayOffers, ruleConfig) { offers, rules ->
    var streak = 0
    for (offer in offers) {
      when (offer.driverDecisionName) {
        DriverDecision.REJECTED.name -> streak++
        DriverDecision.ACCEPTED.name -> break
        else -> continue
      }
    }
    overlayStateHolder.updateStreak(
      streak = streak,
      maxStreak = rules.maxConsecutiveRejections,
      enabled = rules.rejectionStreakEnabled
    )
    streak
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  private val _billingMessage = MutableStateFlow<String?>(null)
  val billingMessage: StateFlow<String?> = _billingMessage.asStateFlow()

  private val _decisionMessage = MutableStateFlow<String?>(null)
  val decisionMessage: StateFlow<String?> = _decisionMessage.asStateFlow()

  private val _otaState = MutableStateFlow(OtaUiState())
  val otaState: StateFlow<OtaUiState> = _otaState.asStateFlow()

  private var lastAutoOtaAttemptMillis = 0L

  fun selectHistoryDate(dateIso: String) {
    _selectedHistoryDateIso.value = dateIso
  }

  fun completeOnboarding(profile: DriverProfile, rules: RuleConfig) {
    viewModelScope.launch {
      repository.saveOnboardingAndRules(profile, rules)
      repository.ensureTodayDayExists()
    }
  }

  fun updateProfile(profile: DriverProfile) {
    val previousUrl = driverProfile.value?.otaUpdateUrl
    viewModelScope.launch {
      repository.saveProfile(profile)
      if (previousUrl != null && previousUrl != profile.otaUpdateUrl) {
        checkForUpdatesOnAppOpen(force = true)
      }
    }
  }

  fun updateRules(rules: RuleConfig) {
    viewModelScope.launch {
      repository.saveRules(rules)
    }
  }

  fun applySuggestedMinPerKm(suggestedValue: Double) {
    viewModelScope.launch {
      val currentRules = repository.ruleConfigFlow.first()
      repository.saveRules(
        currentRules.copy(
          minPerKmEnabled = true,
          minPerKmMxn = suggestedValue
        )
      )
    }
  }

  fun updateRegexConfig(config: RegexConfig) {
    viewModelScope.launch {
      repository.saveRegexConfig(config)
    }
  }

  fun onShiftStartedInDb() {
    viewModelScope.launch {
      repository.startShift()
    }
  }

  fun onShiftStoppedInDb() {
    viewModelScope.launch {
      repository.stopShift()
      overlayStateHolder.setShiftStopped()
    }
  }

  fun simulateRawOfferText(rawText: String) {
    viewModelScope.launch {
      when (val parsed = repository.parseRawOfferText(rawText)) {
        is OfferParseResult.Success -> {
          val rules = ruleConfig.value
          val (offerId, result) = repository.evaluateAndRecordOffer(parsed.offer, "Simulador OCR")
          val streak = repository.computeCurrentRejectionStreak()
          overlayStateHolder.updateOfferVerdict(
            offerId = offerId,
            offer = parsed.offer,
            result = result,
            fingerprint = repository.offerFingerprint(parsed.offer),
            source = "Simulador OCR",
            streak = streak,
            maxStreak = rules.maxConsecutiveRejections,
            streakEnabled = rules.rejectionStreakEnabled
          )
        }
        is OfferParseResult.Failure -> {
          overlayStateHolder.reportParsingFailed(
            message = parsed.reason,
            rawText = rawText,
            source = "Simulador OCR"
          )
        }
      }
    }
  }

  fun recordDecision(offerId: Long, decision: DriverDecision, clearTodayCard: Boolean = false) {
    viewModelScope.launch {
      val changed = repository.recordDriverDecision(offerId, decision)
      if (clearTodayCard) {
        overlayStateHolder.clearLastEvaluatedOffer()
      }
      val msg = when {
        !changed && decision == DriverDecision.ACCEPTED -> "Este viaje ya estaba marcado como aceptado"
        !changed && decision == DriverDecision.REJECTED -> "Este viaje ya estaba marcado como rechazado"
        decision == DriverDecision.ACCEPTED -> "Viaje aceptado · guardado en Historial"
        decision == DriverDecision.REJECTED -> "Viaje rechazado · guardado en Historial"
        else -> null
      }
      if (msg != null) {
        _decisionMessage.value = msg
      }
    }
  }

  fun clearDecisionMessage() {
    _decisionMessage.value = null
  }

  fun updateDayManual(day: DaySummaryEntity) {
    viewModelScope.launch {
      repository.updateDaySummaryManual(day)
    }
  }

  fun purchaseRemoveAds() {
    viewModelScope.launch {
      billingManager.purchaseRemoveAdsPlaceholder().onSuccess {
        _billingMessage.value = "Anuncios desactivados (compra simulada)."
      }
    }
  }

  fun clearBillingMessage() {
    _billingMessage.value = null
  }

  fun reopenOnboarding() {
    viewModelScope.launch {
      val current = driverProfile.value ?: return@launch
      repository.saveProfile(current.copy(onboardingCompleted = false))
    }
  }

  fun checkForUpdatesOnAppOpen(force: Boolean = false) {
    if (!BuildConfig.ENABLE_OTA_UPDATER || !otaManager.isSupported()) return
    val currentState = _otaState.value
    if (currentState.isChecking || currentState.isDownloading) return
    val now = System.currentTimeMillis()
    val shouldCheck = force ||
      lastAutoOtaAttemptMillis == 0L ||
      (currentState.availableUpdate == null && now - lastAutoOtaAttemptMillis >= 30_000L)
    if (!shouldCheck) return
    lastAutoOtaAttemptMillis = now
    checkForUpdatesInternal(manual = false)
  }

  fun checkForUpdatesDuringShiftIfDue() {
    if (!BuildConfig.ENABLE_OTA_UPDATER || !otaManager.isSupported()) return
    val prof = driverProfile.value ?: return
    val oneDayMs = 24L * 60L * 60L * 1000L
    if (System.currentTimeMillis() - prof.lastOtaCheckMillis >= oneDayMs) {
      checkForUpdatesInternal(manual = false)
    }
  }

  fun checkForUpdatesManually() {
    if (!BuildConfig.ENABLE_OTA_UPDATER || !otaManager.isSupported()) return
    checkForUpdatesInternal(manual = true)
  }

  private fun checkForUpdatesInternal(manual: Boolean) {
    viewModelScope.launch {
      val prof = repository.driverProfileFlow.first()
      _otaState.update {
        it.copy(
          isChecking = true,
          errorMessage = if (manual) null else it.errorMessage,
          statusMessage = if (manual) "Buscando actualización..." else it.statusMessage
        )
      }
      val fixedUrl = com.example.ota.OtaChannelDefaults.resolveFixedUrl(prof.otaUpdateUrl)
      val result = otaManager.checkForUpdate(
        updateUrl = fixedUrl,
        currentVersionCode = BuildConfig.VERSION_CODE
      )
      repository.updateLastOtaCheckMillis(System.currentTimeMillis())

      when (result) {
        is OtaCheckResult.UpdateAvailable -> {
          _otaState.update {
            it.copy(
              isChecking = false,
              availableUpdate = result.info,
              statusMessage = "Nueva versión disponible: v${result.info.versionName} (cód. ${result.info.versionCode})",
              errorMessage = null,
              dismissedBannerForCode = null
            )
          }
        }
        OtaCheckResult.UpToDate -> {
          _otaState.update {
            it.copy(
              isChecking = false,
              availableUpdate = null,
              statusMessage = if (manual) "Ya tienes la versión más reciente (v${BuildConfig.VERSION_NAME})." else null,
              errorMessage = null
            )
          }
        }
        is OtaCheckResult.Error -> {
          _otaState.update {
            it.copy(
              isChecking = false,
              statusMessage = if (manual) null else it.statusMessage,
              errorMessage = if (manual) result.message else null
            )
          }
        }
      }
    }
  }

  fun startOtaInstall(context: Context): Intent? {
    if (!BuildConfig.ENABLE_OTA_UPDATER || !otaManager.isSupported()) return null
    val update = _otaState.value.availableUpdate ?: return null

    if (!otaManager.canInstallPackages(context)) {
      _otaState.update {
        it.copy(
          needsInstallPermission = true,
          statusMessage = "Activa 'Instalar apps desconocidas' para Acepta o Nel una sola vez."
        )
      }
      return otaManager.createInstallPermissionIntent(context)
    }

    _otaState.update {
      it.copy(
        needsInstallPermission = false,
        isDownloading = true,
        downloadProgress = 0,
        errorMessage = null,
        statusMessage = "Descargando v${update.versionName}..."
      )
    }

    viewModelScope.launch {
      when (
        val res = otaManager.downloadAndInstallApk(context, update.apkUrl) { pct ->
          _otaState.update { it.copy(downloadProgress = pct) }
        }
      ) {
        OtaInstallResult.InstallerLaunched -> {
          _otaState.update {
            it.copy(
              isDownloading = false,
              downloadProgress = 100,
              statusMessage = "Instalador abierto."
            )
          }
        }
        OtaInstallResult.NeedsInstallPermission -> {
          _otaState.update {
            it.copy(
              isDownloading = false,
              needsInstallPermission = true,
              statusMessage = "Activa 'Instalar apps desconocidas' para continuar."
            )
          }
        }
        is OtaInstallResult.Error -> {
          _otaState.update {
            it.copy(
              isDownloading = false,
              errorMessage = res.message,
              statusMessage = null
            )
          }
        }
      }
    }
    return null
  }

  fun onInstallPermissionReturned(context: Context) {
    if (_otaState.value.needsInstallPermission && otaManager.canInstallPackages(context)) {
      _otaState.update { it.copy(needsInstallPermission = false) }
      startOtaInstall(context)
    }
  }

  fun dismissOtaBanner() {
    _otaState.update { it.copy(dismissedBannerForCode = it.availableUpdate?.versionCode) }
  }
}
