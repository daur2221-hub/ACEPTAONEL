package com.example.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.AceptaONelApp
import com.example.BuildConfig
import com.example.domain.engine.OfferParseResult
import com.example.domain.model.CaptureMethod
import com.example.domain.model.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Fallback AccessibilityService (for private test APKs only, never the Play Store publishing path).
 * Reads visible text on-device only when a DiDi offer ('Aceptar' or 'Moto') is visible
 * at most 1 frame per second, and NEVER taps or interacts with DiDi.
 */
class DiDiOfferAccessibilityService : AccessibilityService() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var lastProcessedTimestamp = 0L
  private var lastActiveTripSeenTimestamp = 0L
  private var consecutiveNonTripIdleFrames = 0

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (!BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK) return
    if (event == null) return
    val app = application as? AceptaONelApp ?: return
    val overlayState = app.container.overlayStateHolder
    val currentState = overlayState.state.value
    if (!currentState.isShiftActive) return

    if (currentState.activeCaptureMethod == CaptureMethod.SCREEN_SHARING) return

    val pkg = event.packageName?.toString().orEmpty()
    if (pkg == packageName) return

    val now = System.currentTimeMillis()
    if (now - lastProcessedTimestamp < 1000L) return
    lastProcessedTimestamp = now

    val root = rootInActiveWindow ?: return
    if (root.packageName?.toString() == packageName) return
    val textBuilder = StringBuilder()
    collectNodeText(root, textBuilder)
    val rawText = textBuilder.toString().trim()
    val repo = app.container.repository
    if (rawText.length < 6) {
      overlayState.setCaptureIdle()
      return
    }

    val offerVisible = repo.isDiDiOfferVisible(rawText)
    val onActiveTrip = when {
      repo.isOnActiveTripScreen(rawText) -> {
        lastActiveTripSeenTimestamp = now
        consecutiveNonTripIdleFrames = 0
        true
      }
      repo.isIdleSearchingMap(rawText) && !offerVisible -> {
        lastActiveTripSeenTimestamp = 0L
        consecutiveNonTripIdleFrames = 0
        false
      }
      else -> {
        if (!offerVisible) {
          consecutiveNonTripIdleFrames++
          if (consecutiveNonTripIdleFrames >= 2) {
            lastActiveTripSeenTimestamp = 0L
          }
        }
        lastActiveTripSeenTimestamp > 0L && (now - lastActiveTripSeenTimestamp) <= 120_000L
      }
    }

    if (!offerVisible) {
      overlayState.setCaptureIdle(isOnActiveTrip = onActiveTrip)
      return
    }

    if (overlayState.state.value.dismissedFingerprint == null) {
      overlayState.setCaptureReading(rawText = rawText, source = "Accesibilidad", isOnActiveTrip = onActiveTrip)
    }

    scope.launch {
      val rules = repo.ruleConfigFlow.first()
      when (val parsed = repo.parseRawOfferText(rawText)) {
        is OfferParseResult.Success -> {
          val fingerprint = repo.offerFingerprint(parsed.offer)
          if (fingerprint == overlayState.state.value.dismissedFingerprint) {
            return@launch
          }
          val currentDecision = overlayState.state.value.lastDecision
          if (fingerprint == overlayState.state.value.lastOfferFingerprint &&
            currentDecision?.verdict != Verdict.PENDIENTE
          ) {
            overlayState.recordRawCaptureDebug(
              rawText = rawText,
              source = "Accesibilidad",
              parseStatus = "Misma oferta detectada (sin duplicar)"
            )
            return@launch
          }
          val (offerId, result) = repo.evaluateAndRecordOffer(
            offer = parsed.offer,
            sourceMethod = "Accesibilidad"
          )
          val streak = repo.computeCurrentRejectionStreak()
          overlayState.updateOfferVerdict(
            offerId = offerId,
            offer = parsed.offer,
            result = result,
            fingerprint = fingerprint,
            source = "Accesibilidad",
            streak = streak,
            maxStreak = rules.maxConsecutiveRejections,
            streakEnabled = rules.rejectionStreakEnabled,
            isOnActiveTrip = onActiveTrip
          )
        }
        is OfferParseResult.Failure -> {
          overlayState.reportParsingFailed(
            message = parsed.reason,
            rawText = rawText,
            source = "Accesibilidad"
          )
        }
      }
    }
  }

  private fun collectNodeText(node: AccessibilityNodeInfo?, out: StringBuilder) {
    if (node == null) return
    node.text?.let {
      if (it.isNotBlank()) {
        out.append(it).append('\n')
      }
    }
    node.contentDescription?.let {
      if (it.isNotBlank()) {
        out.append(it).append('\n')
      }
    }
    for (i in 0 until node.childCount) {
      collectNodeText(node.getChild(i), out)
    }
  }

  override fun onInterrupt() = Unit

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }
}
