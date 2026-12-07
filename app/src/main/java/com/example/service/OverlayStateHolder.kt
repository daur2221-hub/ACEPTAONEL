package com.example.service

import com.example.domain.model.CaptureActivityState
import com.example.domain.model.CaptureMethod
import com.example.domain.model.DecisionResult
import com.example.domain.model.OfferInput
import com.example.domain.model.Verdict
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class OverlayUiState(
  val isShiftActive: Boolean = false,
  val isOverlayFrameEnabled: Boolean = true,
  val activeCaptureMethod: CaptureMethod = CaptureMethod.AUTOMATIC,
  val captureActivityState: CaptureActivityState = CaptureActivityState.STOPPED,
  val captureStatusText: String = "Turno detenido",
  val isOfferOnScreen: Boolean = false,
  val isOnActiveTrip: Boolean = false,
  val dismissedFingerprint: String? = null,
  val currentVerdict: Verdict = Verdict.SIN_REGLA,
  val verdictReason: String = "En espera de oferta DiDi...",
  val estimatedProfitMxn: Double? = null,
  val lastOffer: OfferInput? = null,
  val lastDecision: DecisionResult? = null,
  val lastOfferId: Long? = null,
  val lastOfferFingerprint: String? = null,
  val parsingFailed: Boolean = false,
  val parsingFailureMessage: String? = null,
  val currentRejectionStreak: Int = 0,
  val maxRejectionStreak: Int = 2,
  val rejectionStreakEnabled: Boolean = false,
  val lastRawOcrText: String = "",
  val lastRawOcrTimestamp: Long? = null,
  val lastCaptureSource: String = "",
  val lastParseStatusText: String = "Sin capturas aún"
)

class OverlayStateHolder {
  private val _state = MutableStateFlow(OverlayUiState())
  val state: StateFlow<OverlayUiState> = _state.asStateFlow()

  fun setShiftStarted(method: CaptureMethod, status: String) {
    _state.update {
      it.copy(
        isShiftActive = true,
        isOverlayFrameEnabled = true,
        activeCaptureMethod = method,
        captureActivityState = CaptureActivityState.IDLE,
        captureStatusText = status,
        isOfferOnScreen = false,
        isOnActiveTrip = false,
        dismissedFingerprint = null,
        currentVerdict = Verdict.SIN_REGLA,
        verdictReason = "En espera de oferta DiDi...",
        parsingFailed = false,
        parsingFailureMessage = null
      )
    }
  }

  fun setShiftStopped() {
    _state.update {
      it.copy(
        isShiftActive = false,
        captureActivityState = CaptureActivityState.STOPPED,
        captureStatusText = "Turno detenido",
        isOfferOnScreen = false,
        isOnActiveTrip = false,
        dismissedFingerprint = null,
        parsingFailed = false,
        parsingFailureMessage = null,
        lastOfferFingerprint = null
      )
    }
  }

  fun setCaptureIdle(isOnActiveTrip: Boolean = false) {
    _state.update {
      if (it.captureActivityState == CaptureActivityState.IDLE &&
        !it.parsingFailed &&
        !it.isOfferOnScreen &&
        it.isOnActiveTrip == isOnActiveTrip &&
        it.dismissedFingerprint == null
      ) {
        it
      } else {
        it.copy(
          captureActivityState = CaptureActivityState.IDLE,
          isOfferOnScreen = false,
          isOnActiveTrip = isOnActiveTrip,
          dismissedFingerprint = null,
          parsingFailed = false,
          parsingFailureMessage = null,
          currentVerdict = Verdict.SIN_REGLA,
          verdictReason = "En espera de oferta DiDi...",
          estimatedProfitMxn = null,
          lastOfferFingerprint = null
        )
      }
    }
  }

  fun dismissVerdictOverlay() {
    _state.update {
      it.copy(
        isOfferOnScreen = false,
        captureActivityState = if (it.isShiftActive) CaptureActivityState.IDLE else CaptureActivityState.STOPPED,
        dismissedFingerprint = it.lastOfferFingerprint,
        currentVerdict = Verdict.SIN_REGLA,
        verdictReason = "En espera de oferta DiDi...",
        estimatedProfitMxn = null
      )
    }
  }

  fun resetCaptureCycle() {
    _state.update {
      it.copy(
        captureActivityState = CaptureActivityState.IDLE,
        captureStatusText = "Captura reiniciada · Capturando",
        isOfferOnScreen = false,
        dismissedFingerprint = null,
        parsingFailed = false,
        parsingFailureMessage = null,
        lastOfferFingerprint = null,
        currentVerdict = Verdict.SIN_REGLA,
        verdictReason = "En espera de oferta DiDi...",
        estimatedProfitMxn = null,
        lastParseStatusText = "Captura reiniciada manualmente"
      )
    }
  }

  fun setCaptureReading(rawText: String, source: String, isOnActiveTrip: Boolean = false) {
    _state.update {
      it.copy(
        captureActivityState = CaptureActivityState.READING,
        isOfferOnScreen = true,
        isOnActiveTrip = isOnActiveTrip,
        lastRawOcrText = rawText,
        lastRawOcrTimestamp = System.currentTimeMillis(),
        lastCaptureSource = source
      )
    }
  }

  fun recordRawCaptureDebug(rawText: String, source: String, parseStatus: String) {
    _state.update {
      it.copy(
        lastRawOcrText = rawText,
        lastRawOcrTimestamp = System.currentTimeMillis(),
        lastCaptureSource = source,
        lastParseStatusText = parseStatus
      )
    }
  }

  fun toggleOverlayFrame() {
    _state.update { it.copy(isOverlayFrameEnabled = !it.isOverlayFrameEnabled) }
  }

  fun setOverlayFrameEnabled(enabled: Boolean) {
    _state.update { it.copy(isOverlayFrameEnabled = enabled) }
  }

  fun updateCaptureStatus(method: CaptureMethod, status: String) {
    _state.update { it.copy(activeCaptureMethod = method, captureStatusText = status) }
  }

  fun updateOfferVerdict(
    offerId: Long,
    offer: OfferInput,
    result: DecisionResult,
    fingerprint: String,
    source: String,
    streak: Int,
    maxStreak: Int,
    streakEnabled: Boolean,
    isOnActiveTrip: Boolean = false
  ) {
    _state.update {
      val suppressedByDismiss = it.dismissedFingerprint != null && it.dismissedFingerprint == fingerprint
      it.copy(
        isOfferOnScreen = !suppressedByDismiss,
        isOnActiveTrip = isOnActiveTrip,
        dismissedFingerprint = if (suppressedByDismiss) it.dismissedFingerprint else null,
        currentVerdict = if (suppressedByDismiss) Verdict.SIN_REGLA else result.verdict,
        verdictReason = if (suppressedByDismiss) "En espera de oferta DiDi..." else result.reason,
        estimatedProfitMxn = if (suppressedByDismiss) null else result.estimatedProfitMxn,
        lastOffer = offer,
        lastDecision = result,
        lastOfferId = offerId,
        lastOfferFingerprint = fingerprint,
        parsingFailed = false,
        parsingFailureMessage = null,
        currentRejectionStreak = streak,
        maxRejectionStreak = maxStreak,
        rejectionStreakEnabled = streakEnabled,
        lastRawOcrText = offer.rawText.ifBlank { it.lastRawOcrText },
        lastRawOcrTimestamp = if (offer.rawText.isNotBlank()) System.currentTimeMillis() else it.lastRawOcrTimestamp,
        lastCaptureSource = source,
        lastParseStatusText = "Parseo OK: $${offer.fareMxn} · recogida ${offer.pickupMinutes}m/${offer.pickupKm}km · viaje ${offer.tripMinutes}m/${offer.tripKm}km"
      )
    }
  }

  fun reportParsingFailed(message: String, rawText: String, source: String) {
    _state.update {
      it.copy(
        // Keep capture non-blocking and never trap the bubble or hide future offers
        isOfferOnScreen = false,
        captureActivityState = CaptureActivityState.IDLE,
        parsingFailed = false,
        parsingFailureMessage = message,
        lastRawOcrText = rawText,
        lastRawOcrTimestamp = System.currentTimeMillis(),
        lastCaptureSource = source,
        lastParseStatusText = "No se pudo leer completo: $message"
      )
    }
  }

  fun clearLastEvaluatedOffer() {
    _state.update {
      it.copy(
        isOfferOnScreen = false,
        dismissedFingerprint = null,
        currentVerdict = Verdict.SIN_REGLA,
        verdictReason = "En espera de oferta DiDi...",
        estimatedProfitMxn = null,
        lastOffer = null,
        lastDecision = null,
        lastOfferId = null,
        lastOfferFingerprint = null
      )
    }
  }

  fun updateStreak(streak: Int, maxStreak: Int, enabled: Boolean) {
    _state.update {
      it.copy(
        currentRejectionStreak = streak,
        maxRejectionStreak = maxStreak,
        rejectionStreakEnabled = enabled
      )
    }
  }
}
