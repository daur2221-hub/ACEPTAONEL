package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.AceptaONelApp
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.domain.engine.OfferParseResult
import com.example.domain.model.CaptureActivityState
import com.example.domain.model.CaptureMethod
import com.example.domain.model.Verdict
import com.example.ui.overlay.FloatingControlBubble
import com.example.ui.overlay.VerdictFrameOverlay
import com.example.ui.theme.AceptaONelTheme
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Foreground service handling:
 * 1) Persistent notification with clear Stop action
 * 2) Offer-triggered MediaProjection capture (<= 1 fps while offer is visible; idle otherwise)
 * 3) On-device ML Kit Text Recognition + strict parsing + offer deduplication
 * 4) SYSTEM_ALERT_WINDOW verdict frame + draggable control bubble
 */
class ShiftCaptureService : Service() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val textRecognizer by lazy {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  }

  private var windowManager: WindowManager? = null
  private var frameOverlayView: ComposeView? = null
  private var bubbleOverlayView: ComposeView? = null
  private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
  private var bubbleLayoutParams: WindowManager.LayoutParams? = null

  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var imageReader: ImageReader? = null

  private var lastFrameTimestamp = 0L
  private val isProcessingOcr = AtomicBoolean(false)
  private var lastActiveTripSeenTimestamp = 0L
  private var consecutiveNonTripIdleFrames = 0

  private val offerExpiryRunnable = Runnable {
    val app = application as? AceptaONelApp ?: return@Runnable
    val holder = app.container.overlayStateHolder
    if (holder.state.value.isOfferOnScreen) {
      holder.setCaptureIdle(
        isOnActiveTrip = System.currentTimeMillis() - lastActiveTripSeenTimestamp <= ACTIVE_TRIP_CONTEXT_WINDOW_MS
      )
    }
  }

  private val projectionCallback = object : MediaProjection.Callback() {
    override fun onStop() {
      mainHandler.post {
        releaseMediaProjection()
        val app = application as? AceptaONelApp ?: return@post
        val state = app.container.overlayStateHolder
        if (state.state.value.isShiftActive) {
          state.setCaptureIdle()
          val fallbackMethod = if (BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK &&
            state.state.value.activeCaptureMethod == CaptureMethod.AUTOMATIC
          ) {
            CaptureMethod.AUTOMATIC
          } else {
            state.state.value.activeCaptureMethod
          }
          state.updateCaptureStatus(
            fallbackMethod,
            "Pantalla compartida pausada · toca reiniciar para reactivar"
          )
        }
      }
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val app = application as? AceptaONelApp ?: return START_NOT_STICKY
    val action = intent?.action ?: ACTION_START_SHIFT

    if (action == ACTION_STOP_SHIFT) {
      cancelOfferExpiryTimer()
      scope.launch {
        app.container.repository.stopShift()
        app.container.overlayStateHolder.setShiftStopped()
        detachFrameOverlayWindow()
        stopSelf()
      }
      return START_NOT_STICKY
    }

    if (action == ACTION_RESTART_CAPTURE) {
      cancelOfferExpiryTimer()
      lastFrameTimestamp = 0L
      isProcessingOcr.set(false)
      app.container.overlayStateHolder.resetCaptureCycle()
      return START_STICKY
    }

    val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
      ?: Activity.RESULT_CANCELED
    @Suppress("DEPRECATION")
    val projectionData: Intent? = intent?.getParcelableExtra(EXTRA_PROJECTION_DATA)
    val methodName = intent?.getStringExtra(EXTRA_CAPTURE_METHOD) ?: CaptureMethod.AUTOMATIC.name
    val captureMethod = runCatching { CaptureMethod.valueOf(methodName) }
      .getOrDefault(CaptureMethod.AUTOMATIC)

    val notification = buildNotification()
    if (projectionData != null && resultCode == Activity.RESULT_OK) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
      startMediaProjection(resultCode, projectionData)
      app.container.overlayStateHolder.setShiftStarted(
        method = captureMethod,
        status = "En espera de oferta DiDi (≤ 1 fps)"
      )
    } else {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startForeground(NOTIFICATION_ID, notification)
      }
      val resolvedMethod = if (!BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK &&
        captureMethod == CaptureMethod.ACCESSIBILITY_FALLBACK
      ) {
        CaptureMethod.AUTOMATIC
      } else {
        captureMethod
      }
      val fallbackStatus = when (resolvedMethod) {
        CaptureMethod.ACCESSIBILITY_FALLBACK -> "Lectura de pantalla (solo prueba) en espera"
        CaptureMethod.AUTOMATIC -> if (BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK) {
          "Respaldo automático en espera"
        } else {
          "Captura de pantalla pendiente"
        }
        CaptureMethod.SCREEN_SHARING -> "Compartir pantalla pendiente"
      }
      app.container.overlayStateHolder.setShiftStarted(
        method = resolvedMethod,
        status = fallbackStatus
      )
    }

    attachOverlaysIfPermitted()
    return START_STICKY
  }

  private fun startMediaProjection(resultCode: Int, data: Intent) {
    releaseMediaProjection()
    val manager = getSystemService(MediaProjectionManager::class.java) ?: return
    val projection = manager.getMediaProjection(resultCode, data) ?: return
    mediaProjection = projection
    projection.registerCallback(projectionCallback, mainHandler)

    val metrics = resources.displayMetrics
    val width = (metrics.widthPixels / 2).coerceAtLeast(360)
    val height = (metrics.heightPixels / 2).coerceAtLeast(640)
    val density = metrics.densityDpi

    val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
    imageReader = reader
    reader.setOnImageAvailableListener({ r ->
      val now = System.currentTimeMillis()
      val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener

      // Strictly enforce at most 1 frame per second
      if (now - lastFrameTimestamp < 1000L || isProcessingOcr.get()) {
        image.close()
        return@setOnImageAvailableListener
      }
      lastFrameTimestamp = now

      val plane = image.planes.firstOrNull()
      if (plane == null) {
        image.close()
        return@setOnImageAvailableListener
      }

      val buffer = plane.buffer
      val pixelStride = plane.pixelStride
      val rowStride = plane.rowStride
      val rowPadding = rowStride - pixelStride * width
      val fullBitmap = Bitmap.createBitmap(
        width + rowPadding / pixelStride,
        height,
        Bitmap.Config.ARGB_8888
      )
      fullBitmap.copyPixelsFromBuffer(buffer)
      image.close()

      // Mask our own floating bubble before OCR so ML Kit never reads Acepta o Nel UI
      maskOverlayViewOnBitmap(
        bitmap = fullBitmap,
        overlayView = bubbleOverlayView,
        screenWidthPx = metrics.widthPixels,
        screenHeightPx = metrics.heightPixels,
        bitmapWidth = width,
        bitmapHeight = height
      )

      // Crop to bottom 66% of the screen where the DiDi offer bottom card sits,
      // excluding the top verdict banner and top map earnings/surge indicators.
      val cropTop = (height * 0.34f).toInt().coerceIn(0, height - 1)
      val cropHeight = (height - cropTop).coerceAtLeast(1)
      val bottomCardBitmap = Bitmap.createBitmap(fullBitmap, 0, cropTop, width, cropHeight)
      if (bottomCardBitmap != fullBitmap) {
        fullBitmap.recycle()
      }

      val app = application as? AceptaONelApp
      val overlayState = app?.container?.overlayStateHolder
      val orangeButtonDetected = hasOrangeAceptarButton(bottomCardBitmap)

      isProcessingOcr.set(true)
      val inputImage = InputImage.fromBitmap(bottomCardBitmap, 0)
      textRecognizer.process(inputImage)
        .addOnSuccessListener { visionText ->
          val filteredText = visionText.textBlocks
            .flatMap { it.text.lines() }
            .map { it.trim() }
            .filter { line -> !isOwnOverlayNoiseLine(line) }
            .joinToString("\n")
            .trim()

          if (filteredText.isNotBlank()) {
            processCapturedText(filteredText, orangeButtonDetected)
          } else {
            overlayState?.setCaptureIdle()
          }
        }
        .addOnFailureListener {
          overlayState?.setCaptureIdle()
        }
        .addOnCompleteListener {
          bottomCardBitmap.recycle()
          isProcessingOcr.set(false)
        }
    }, mainHandler)

    virtualDisplay = projection.createVirtualDisplay(
      "AceptaONelCapture",
      width,
      height,
      density,
      DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
      reader.surface,
      null,
      mainHandler
    )
  }

  private fun maskOverlayViewOnBitmap(
    bitmap: Bitmap,
    overlayView: View?,
    screenWidthPx: Int,
    screenHeightPx: Int,
    bitmapWidth: Int,
    bitmapHeight: Int
  ) {
    if (overlayView == null || !overlayView.isAttachedToWindow || overlayView.visibility != View.VISIBLE) return
    val vw = overlayView.width
    val vh = overlayView.height
    if (vw <= 0 || vh <= 0 || screenWidthPx <= 0 || screenHeightPx <= 0) return

    val loc = IntArray(2)
    overlayView.getLocationOnScreen(loc)
    val scaleX = bitmapWidth.toFloat() / screenWidthPx.toFloat()
    val scaleY = bitmapHeight.toFloat() / screenHeightPx.toFloat()

    val pad = 6f
    val left = (loc[0] * scaleX - pad).coerceIn(0f, bitmapWidth.toFloat())
    val top = (loc[1] * scaleY - pad).coerceIn(0f, bitmapHeight.toFloat())
    val right = ((loc[0] + vw) * scaleX + pad).coerceIn(left, bitmapWidth.toFloat())
    val bottom = ((loc[1] + vh) * scaleY + pad).coerceIn(top, bitmapHeight.toFloat())
    if (right <= left || bottom <= top) return

    val canvas = Canvas(bitmap)
    val paint = Paint().apply {
      color = Color.rgb(20, 20, 22)
      style = Paint.Style.FILL
    }
    canvas.drawRect(left, top, right, bottom, paint)
  }

  private fun isOwnOverlayNoiseLine(line: String): Boolean {
    if (line.isBlank()) return true
    if (line.contains("Acepta o Nel", ignoreCase = true)) return true
    if (line.equals(CaptureActivityState.IDLE.labelEs, ignoreCase = true)) return true
    if (line.equals(CaptureActivityState.READING.labelEs, ignoreCase = true)) return true
    if (line.equals(CaptureActivityState.STOPPED.labelEs, ignoreCase = true)) return true
    return OWN_OVERLAY_LINE_REGEX.containsMatchIn(line)
  }

  /**
   * Fast pixel check (< 1ms) on the lower region of the bottom-card crop for DiDi's orange 'Aceptar' button.
   */
  private fun hasOrangeAceptarButton(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return false

    val startY = (h * 0.45f).toInt().coerceIn(0, h - 1)
    val endY = (h * 0.96f).toInt().coerceIn(startY + 1, h)
    val startX = (w * 0.12f).toInt().coerceIn(0, w - 1)
    val endX = (w * 0.88f).toInt().coerceIn(startX + 1, w)

    var orangeHits = 0
    val stepY = 6
    val stepX = 8
    var y = startY
    while (y < endY) {
      var rowOrange = 0
      var x = startX
      while (x < endX) {
        val pixel = bitmap.getPixel(x, y)
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        if (r >= 195 && g in 55..175 && b <= 90 && (r - b) >= 110 && (r - g) >= 35) {
          rowOrange++
          orangeHits++
        }
        x += stepX
      }
      if (rowOrange >= 10 && orangeHits >= 28) {
        return true
      }
      y += stepY
    }
    return false
  }

  private fun cancelOfferExpiryTimer() {
    mainHandler.removeCallbacks(offerExpiryRunnable)
  }

  private fun rescheduleOfferExpiryTimer() {
    mainHandler.removeCallbacks(offerExpiryRunnable)
    mainHandler.postDelayed(offerExpiryRunnable, OFFER_EXPIRY_FAILSAFE_MS)
  }

  private fun detectActiveTripContext(
    repo: com.example.data.repository.ShiftRepository,
    rawText: String,
    offerVisible: Boolean
  ): Boolean {
    val now = System.currentTimeMillis()
    if (repo.isOnActiveTripScreen(rawText)) {
      lastActiveTripSeenTimestamp = now
      consecutiveNonTripIdleFrames = 0
      return true
    }
    if (repo.isIdleSearchingMap(rawText) && !offerVisible) {
      lastActiveTripSeenTimestamp = 0L
      consecutiveNonTripIdleFrames = 0
      return false
    }
    if (!offerVisible) {
      consecutiveNonTripIdleFrames++
      if (consecutiveNonTripIdleFrames >= 2) {
        lastActiveTripSeenTimestamp = 0L
        return false
      }
    }
    return lastActiveTripSeenTimestamp > 0L && (now - lastActiveTripSeenTimestamp) <= ACTIVE_TRIP_CONTEXT_WINDOW_MS
  }

  private fun processCapturedText(rawText: String, orangeButtonDetected: Boolean) {
    val app = application as? AceptaONelApp ?: return
    val repo = app.container.repository
    val overlayState = app.container.overlayStateHolder

    val offerVisible = repo.isDiDiOfferVisible(rawText, orangeButtonDetected)
    val onActiveTrip = detectActiveTripContext(repo, rawText, offerVisible)
    if (!offerVisible) {
      cancelOfferExpiryTimer()
      overlayState.setCaptureIdle(isOnActiveTrip = onActiveTrip)
      return
    }

    rescheduleOfferExpiryTimer()
    if (overlayState.state.value.dismissedFingerprint == null) {
      overlayState.setCaptureReading(
        rawText = rawText,
        source = "OCR Pantalla",
        isOnActiveTrip = onActiveTrip
      )
    }

    scope.launch(Dispatchers.Default) {
      val rules = repo.ruleConfigFlow.first()
      when (val parsed = repo.parseRawOfferText(rawText, orangeButtonDetected)) {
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
              source = "OCR Pantalla",
              parseStatus = "Misma oferta detectada (sin duplicar)"
            )
            return@launch
          }
          val (offerId, result) = repo.evaluateAndRecordOffer(
            offer = parsed.offer,
            sourceMethod = "OCR Pantalla"
          )
          val streak = repo.computeCurrentRejectionStreak()
          overlayState.updateOfferVerdict(
            offerId = offerId,
            offer = parsed.offer,
            result = result,
            fingerprint = fingerprint,
            source = "OCR Pantalla",
            streak = streak,
            maxStreak = rules.maxConsecutiveRejections,
            streakEnabled = rules.rejectionStreakEnabled,
            isOnActiveTrip = onActiveTrip
          )
        }
        is OfferParseResult.Failure -> {
          // Do NOT burn/record an incomplete offer — expose raw OCR & missing fields in debug view
          cancelOfferExpiryTimer()
          overlayState.reportParsingFailed(
            message = parsed.reason,
            rawText = rawText,
            source = "OCR Pantalla"
          )
        }
      }
    }
  }

  private fun attachOverlaysIfPermitted() {
    if (!Settings.canDrawOverlays(this)) return
    if (bubbleOverlayView != null) return

    val wm = getSystemService(WindowManager::class.java) ?: return
    windowManager = wm

    val lifecycleOwner = overlayLifecycleOwner ?: OverlayLifecycleOwner().also {
      it.onCreate()
      overlayLifecycleOwner = it
    }

    val app = application as AceptaONelApp
    val overlayStateHolder = app.container.overlayStateHolder

    val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION")
      WindowManager.LayoutParams.TYPE_PHONE
    }

    // Draggable floating control bubble (only touchable window; everything outside passes straight to DiDi)
    val bubbleParams = WindowManager.LayoutParams(
      WindowManager.LayoutParams.WRAP_CONTENT,
      WindowManager.LayoutParams.WRAP_CONTENT,
      overlayType,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
      PixelFormat.TRANSLUCENT
    ).apply {
      gravity = Gravity.TOP or Gravity.END
      x = 24
      y = 260
    }
    bubbleLayoutParams = bubbleParams

    val bubbleView = ComposeView(this).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
      setViewTreeLifecycleOwner(lifecycleOwner)
      setViewTreeSavedStateRegistryOwner(lifecycleOwner)
      setViewTreeViewModelStoreOwner(lifecycleOwner)
      setContent {
        AceptaONelTheme(darkTheme = true) {
          val state by overlayStateHolder.state.collectAsState()
          FloatingControlBubble(
            state = state,
            onDrag = { dx, dy ->
              bubbleLayoutParams?.let { params ->
                params.x = (params.x - dx.roundToInt()).coerceAtLeast(0)
                params.y = (params.y + dy.roundToInt()).coerceAtLeast(40)
                runCatching { windowManager?.updateViewLayout(this, params) }
              }
            },
            onOpenApp = {
              val launchIntent = Intent(this@ShiftCaptureService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
              }
              startActivity(launchIntent)
            },
            onToggleOverlay = {
              overlayStateHolder.toggleOverlayFrame()
            },
            onRestartCapture = {
              cancelOfferExpiryTimer()
              lastFrameTimestamp = 0L
              isProcessingOcr.set(false)
              overlayStateHolder.resetCaptureCycle()
              if (mediaProjection == null &&
                state.activeCaptureMethod != CaptureMethod.ACCESSIBILITY_FALLBACK
              ) {
                val launchIntent = Intent(this@ShiftCaptureService, MainActivity::class.java).apply {
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                  putExtra(MainActivity.EXTRA_RELAUNCH_PROJECTION, true)
                }
                startActivity(launchIntent)
              }
            },
            onDismissVerdict = {
              cancelOfferExpiryTimer()
              overlayStateHolder.dismissVerdictOverlay()
            }
          )
        }
      }
    }
    bubbleOverlayView = bubbleView
    wm.addView(bubbleView, bubbleParams)

    // Dynamically attach/remove the non-touchable verdict window so NO invisible overlay sits over DiDi
    scope.launch {
      overlayStateHolder.state.collect { state ->
        val showFullFrame = state.isShiftActive &&
          state.isOverlayFrameEnabled &&
          state.isOfferOnScreen &&
          !state.isOnActiveTrip
        syncFrameOverlayWindow(showFullFrame)
      }
    }
  }

  private fun syncFrameOverlayWindow(shouldShow: Boolean) {
    if (shouldShow) {
      attachFrameOverlayWindow()
    } else {
      detachFrameOverlayWindow()
    }
  }

  private fun attachFrameOverlayWindow() {
    if (frameOverlayView != null || !Settings.canDrawOverlays(this)) return
    val wm = windowManager ?: getSystemService(WindowManager::class.java)?.also { windowManager = it } ?: return
    val lifecycleOwner = overlayLifecycleOwner ?: return
    val app = application as AceptaONelApp
    val overlayStateHolder = app.container.overlayStateHolder

    val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION")
      WindowManager.LayoutParams.TYPE_PHONE
    }

    // Non-touchable, non-focusable top-region window ONLY: leaves bottom 44% (DiDi bottom bar) completely uncovered
    val topRegionHeight = (resources.displayMetrics.heightPixels * 0.56f).toInt().coerceAtLeast(240)
    val frameParams = WindowManager.LayoutParams(
      WindowManager.LayoutParams.MATCH_PARENT,
      topRegionHeight,
      overlayType,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
      PixelFormat.TRANSLUCENT
    ).apply {
      gravity = Gravity.TOP or Gravity.START
      alpha = 0.78f
    }

    val frameView = ComposeView(this).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
      setViewTreeLifecycleOwner(lifecycleOwner)
      setViewTreeSavedStateRegistryOwner(lifecycleOwner)
      setViewTreeViewModelStoreOwner(lifecycleOwner)
      setContent {
        AceptaONelTheme(darkTheme = true) {
          val state by overlayStateHolder.state.collectAsState()
          VerdictFrameOverlay(state = state)
        }
      }
    }
    frameOverlayView = frameView
    runCatching { wm.addView(frameView, frameParams) }.onFailure {
      frameOverlayView = null
    }
  }

  private fun detachFrameOverlayWindow() {
    val view = frameOverlayView ?: return
    frameOverlayView = null
    val wm = windowManager
    runCatching { wm?.removeViewImmediate(view) }.onFailure {
      runCatching { wm?.removeView(view) }
    }
  }

  private fun buildNotification(): Notification {
    val openIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
      },
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val stopIntent = PendingIntent.getService(
      this,
      1,
      Intent(this, ShiftCaptureService::class.java).apply {
        action = ACTION_STOP_SHIFT
      },
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    return NotificationCompat.Builder(this, AceptaONelApp.CHANNEL_SHIFT_CAPTURE)
      .setContentTitle("Acepta o Nel · Turno activo")
      .setContentText("En espera de ofertas DiDi en el dispositivo")
      .setSmallIcon(R.drawable.ic_stat_moto)
      .setOngoing(true)
      .setContentIntent(openIntent)
      .addAction(0, "Detener", stopIntent)
      .build()
  }

  private fun releaseMediaProjection() {
    runCatching { virtualDisplay?.release() }
    virtualDisplay = null
    runCatching { imageReader?.close() }
    imageReader = null
    runCatching {
      mediaProjection?.unregisterCallback(projectionCallback)
      mediaProjection?.stop()
    }
    mediaProjection = null
  }

  private fun detachOverlays() {
    cancelOfferExpiryTimer()
    detachFrameOverlayWindow()
    val wm = windowManager
    bubbleOverlayView?.let { runCatching { wm?.removeView(it) } }
    bubbleOverlayView = null
    overlayLifecycleOwner?.onDestroy()
    overlayLifecycleOwner = null
  }

  override fun onDestroy() {
    cancelOfferExpiryTimer()
    releaseMediaProjection()
    detachOverlays()
    runCatching { textRecognizer.close() }
    scope.cancel()
    super.onDestroy()
  }

  companion object {
    const val ACTION_START_SHIFT = "com.example.action.START_SHIFT"
    const val ACTION_STOP_SHIFT = "com.example.action.STOP_SHIFT"
    const val ACTION_RESTART_CAPTURE = "com.example.action.RESTART_CAPTURE"
    const val EXTRA_RESULT_CODE = "extra_result_code"
    const val EXTRA_PROJECTION_DATA = "extra_projection_data"
    const val EXTRA_CAPTURE_METHOD = "extra_capture_method"
    private const val NOTIFICATION_ID = 4012
    private const val OFFER_EXPIRY_FAILSAFE_MS = 10_000L
    private const val ACTIVE_TRIP_CONTEXT_WINDOW_MS = 120_000L
    private val OWN_OVERLAY_LINE_REGEX = Regex(
      """^(?:ACEPTA|M[AÁ]S\s+O\s+MENOS|NEL|PENDIENTE|SIN\s+REGLA)$|^(?:Gan\.|Racha\s+\d+|Confirmando\s+distancia|No\s+se\s+pudo\s+leer\s+la\s+distancia|En\s+espera\s+de\s+oferta|Sin\s+reglas\s+activas)""",
      RegexOption.IGNORE_CASE
    )

    fun startWithProjection(
      context: Context,
      resultCode: Int,
      data: Intent,
      captureMethod: CaptureMethod
    ) {
      val intent = Intent(context, ShiftCaptureService::class.java).apply {
        action = ACTION_START_SHIFT
        putExtra(EXTRA_RESULT_CODE, resultCode)
        putExtra(EXTRA_PROJECTION_DATA, data)
        putExtra(EXTRA_CAPTURE_METHOD, captureMethod.name)
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun startFallbackMode(context: Context, captureMethod: CaptureMethod) {
      val intent = Intent(context, ShiftCaptureService::class.java).apply {
        action = ACTION_START_SHIFT
        putExtra(EXTRA_CAPTURE_METHOD, captureMethod.name)
      }
      context.startService(intent)
    }

    fun restartCapture(context: Context) {
      val intent = Intent(context, ShiftCaptureService::class.java).apply {
        action = ACTION_RESTART_CAPTURE
      }
      context.startService(intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, ShiftCaptureService::class.java).apply {
        action = ACTION_STOP_SHIFT
      }
      context.startService(intent)
    }
  }
}
