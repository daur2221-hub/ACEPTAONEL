package com.example.ui.overlay

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CaptureActivityState
import com.example.domain.model.Verdict
import com.example.service.OverlayUiState
import com.example.ui.theme.CharcoalBg
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DiDiOrange
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.OffWhiteText
import com.example.ui.theme.VerdictAceptaColor
import com.example.ui.theme.VerdictMasOMenosColor
import com.example.ui.theme.VerdictNelColor
import com.example.ui.theme.VerdictSinReglaColor
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

fun verdictColor(verdict: Verdict): Color = when (verdict) {
  Verdict.ACEPTA -> VerdictAceptaColor
  Verdict.MAS_O_MENOS -> VerdictMasOMenosColor
  Verdict.NEL -> VerdictNelColor
  Verdict.SIN_REGLA, Verdict.PENDIENTE -> VerdictSinReglaColor
}

/**
 * Non-touchable, non-focusable top-region verdict banner + upper edge glow.
 * - Shown ONLY while a live offer is on screen and driver is NOT on an active trip.
 * - Never covers or paints over DiDi's bottom bar ("Finalizar viaje" / "Aceptar" / "Rechazar").
 * - Hidden immediately and completely as soon as the offer disappears or is dismissed.
 */
@Composable
fun VerdictFrameOverlay(state: OverlayUiState) {
  if (!state.isShiftActive || !state.isOverlayFrameEnabled || !state.isOfferOnScreen || state.isOnActiveTrip) {
    return
  }

  val frameColor by animateColorAsState(
    targetValue = verdictColor(state.currentVerdict),
    label = "verdictFrameColor"
  )
  val pillContentColor = if (state.currentVerdict == Verdict.NEL) Color.White else Color(0xFF0D0D10)

  Box(modifier = Modifier.fillMaxSize()) {
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .testTag("overlay_verdict_glow")
    ) {
      val glowDepth = 42.dp.toPx().coerceAtMost(minOf(size.width, size.height) * 0.4f)
      val sideHeight = (size.height * 0.55f).coerceAtLeast(glowDepth)
      val edgeStops = listOf(
        frameColor.copy(alpha = 0.75f),
        frameColor.copy(alpha = 0.32f),
        frameColor.copy(alpha = 0.08f),
        Color.Transparent
      )

      // Top edge glow fading downward
      drawRect(
        brush = Brush.verticalGradient(
          colors = edgeStops,
          startY = 0f,
          endY = glowDepth
        ),
        topLeft = Offset.Zero,
        size = Size(size.width, glowDepth)
      )

      // Upper left & right side edge glows only (leaves DiDi bottom bar completely untouched)
      drawRect(
        brush = Brush.horizontalGradient(
          colors = edgeStops,
          startX = 0f,
          endX = glowDepth
        ),
        topLeft = Offset.Zero,
        size = Size(glowDepth, sideHeight)
      )

      drawRect(
        brush = Brush.horizontalGradient(
          colors = edgeStops.reversed(),
          startX = size.width - glowDepth,
          endX = size.width
        ),
        topLeft = Offset(size.width - glowDepth, 0f),
        size = Size(glowDepth, sideHeight)
      )
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(top = 34.dp, start = 14.dp, end = 14.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0D0D10).copy(alpha = 0.88f),
        border = BorderStroke(2.dp, frameColor),
        shadowElevation = 10.dp,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .widthIn(max = 420.dp)
          .fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = frameColor,
              modifier = Modifier.testTag("overlay_verdict_pill")
            ) {
              Text(
                text = state.currentVerdict.labelEs,
                color = pillContentColor,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              state.estimatedProfitMxn?.let { profit ->
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = frameColor.copy(alpha = 0.22f)
                ) {
                  Text(
                    text = "Gan. $${profit.roundToInt()}",
                    color = OffWhiteText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }
              if (state.rejectionStreakEnabled || state.currentRejectionStreak > 0) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = CharcoalSurface
                ) {
                  Text(
                    text = "Racha ${state.currentRejectionStreak}/${state.maxRejectionStreak}",
                    color = OffWhiteText,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = state.verdictReason,
            color = OffWhiteText,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("overlay_verdict_reason")
          )
        }
      }
    }
  }
}

/**
 * Draggable floating bubble control:
 * - Collapsed by default and auto-collapses after 3 seconds without interaction
 * - Small status dot: Green when capture is active, Red when capture is inactive (no blinking orange border)
 * - Controls only: open app, toggle frame, restart capture (no manual offer entry)
 */
@Composable
fun FloatingControlBubble(
  state: OverlayUiState,
  onDrag: (Float, Float) -> Unit,
  onOpenApp: () -> Unit,
  onToggleOverlay: () -> Unit,
  onRestartCapture: () -> Unit,
  onDismissVerdict: () -> Unit = {}
) {
  val isCaptureActive = state.isShiftActive && state.captureActivityState != CaptureActivityState.STOPPED
  val captureDotColor = if (isCaptureActive) VerdictAceptaColor else VerdictNelColor

  val statusPillBg = when (state.captureActivityState) {
    CaptureActivityState.READING -> DiDiOrange.copy(alpha = 0.18f)
    CaptureActivityState.IDLE, CaptureActivityState.STOPPED -> CharcoalBg
  }
  val statusTextColor = when (state.captureActivityState) {
    CaptureActivityState.READING -> OffWhiteText
    CaptureActivityState.IDLE, CaptureActivityState.STOPPED -> MutedGrayText
  }

  var isCollapsed by remember { mutableStateOf(true) }
  var interactionNonce by remember { mutableIntStateOf(0) }

  LaunchedEffect(isCollapsed, interactionNonce) {
    if (!isCollapsed) {
      delay(3_000L)
      isCollapsed = true
    }
  }

  val showBubbleOnlyVerdict = state.isShiftActive &&
    state.isOverlayFrameEnabled &&
    state.isOfferOnScreen &&
    state.isOnActiveTrip

  Column(
    horizontalAlignment = Alignment.End,
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    if (isCollapsed) {
      if (showBubbleOnlyVerdict) {
        val vColor = verdictColor(state.currentVerdict)
        val vTextColor = if (state.currentVerdict == Verdict.NEL) Color.White else Color(0xFF0D0D10)
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = CharcoalSurface.copy(alpha = 0.96f),
          border = BorderStroke(2.dp, vColor),
          shadowElevation = 10.dp,
          modifier = Modifier
            .pointerInput(Unit) {
              detectDragGestures { change, dragAmount ->
                change.consume()
                onDrag(dragAmount.x, dragAmount.y)
              }
            }
            .testTag("overlay_bubble_verdict_chip")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable {
                  isCollapsed = false
                  interactionNonce++
                }
                .testTag("overlay_bubble_collapsed")
            ) {
              Icon(
                imageVector = Icons.Filled.TwoWheeler,
                contentDescription = "Expandir burbuja de Acepta o Nel",
                tint = OffWhiteText,
                modifier = Modifier.size(18.dp)
              )
              Box(
                modifier = Modifier
                  .align(Alignment.BottomEnd)
                  .padding(3.dp)
                  .testTag("overlay_bubble_status_dot")
                  .semantics {
                    contentDescription = if (isCaptureActive) "Captura activa" else "Captura inactiva"
                  }
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(captureDotColor)
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = vColor
            ) {
              Text(
                text = state.currentVerdict.labelEs,
                color = vTextColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
            state.estimatedProfitMxn?.let { profit ->
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "$${profit.roundToInt()}",
                color = OffWhiteText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
            IconButton(
              onClick = onDismissVerdict,
              modifier = Modifier
                .size(32.dp)
                .testTag("overlay_bubble_dismiss_verdict")
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Ocultar aviso de Acepta o Nel",
                tint = MutedGrayText,
                modifier = Modifier.size(16.dp)
              )
            }
          }
        }
        return@Column
      }

      Surface(
        shape = CircleShape,
        color = CharcoalSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, CharcoalBorder),
        shadowElevation = 10.dp,
        modifier = Modifier
          .size(50.dp)
          .pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
              change.consume()
              onDrag(dragAmount.x, dragAmount.y)
            }
          }
          .clickable {
            isCollapsed = false
            interactionNonce++
          }
          .testTag("overlay_bubble_collapsed")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Icon(
            imageVector = Icons.Filled.TwoWheeler,
            contentDescription = "Expandir burbuja de Acepta o Nel",
            tint = OffWhiteText,
            modifier = Modifier.size(24.dp)
          )
          Box(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(5.dp)
              .testTag("overlay_bubble_status_dot")
              .semantics {
                contentDescription = if (isCaptureActive) "Captura activa" else "Captura inactiva"
              }
              .size(10.dp)
              .clip(CircleShape)
              .background(captureDotColor)
          )
        }
      }
      return@Column
    }

    val expandedBorderColor by animateColorAsState(
      targetValue = if (state.isOverlayFrameEnabled) DiDiOrange else CharcoalBorder,
      label = "expandedBubbleBorder"
    )

    Surface(
      shape = RoundedCornerShape(28.dp),
      color = CharcoalSurface.copy(alpha = 0.96f),
      border = BorderStroke(1.5.dp, expandedBorderColor),
      shadowElevation = 10.dp,
      modifier = Modifier
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            interactionNonce++
            onDrag(dragAmount.x, dragAmount.y)
          }
        }
        .testTag("overlay_bubble_expanded")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
      ) {
        // Main bubble icon -> opens full app
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(DiDiOrange.copy(alpha = 0.18f))
            .clickable {
              interactionNonce++
              onOpenApp()
            }
            .testTag("overlay_bubble_open_app")
        ) {
          Icon(
            imageVector = Icons.Filled.TwoWheeler,
            contentDescription = "Abrir Acepta o Nel",
            tint = DiDiOrange,
            modifier = Modifier.size(24.dp)
          )
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Capture state pill (En espera / Leyendo / Detenido)
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = statusPillBg,
          border = BorderStroke(1.dp, CharcoalBorder),
          modifier = Modifier.testTag("overlay_bubble_capture_state")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(captureDotColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = state.captureActivityState.labelEs,
              color = statusTextColor,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }

        Spacer(modifier = Modifier.width(2.dp))

        // Overlay ON/OFF toggle button
        IconButton(
          onClick = {
            interactionNonce++
            onToggleOverlay()
          },
          modifier = Modifier
            .size(42.dp)
            .testTag("overlay_bubble_toggle_frame")
        ) {
          Icon(
            imageVector = if (state.isOverlayFrameEnabled) Icons.Filled.Layers else Icons.Filled.LayersClear,
            contentDescription = if (state.isOverlayFrameEnabled) "Apagar marco" else "Encender marco",
            tint = if (state.isOverlayFrameEnabled) DiDiOrange else MutedGrayText
          )
        }

        // Restart capture button (resets OCR & fingerprint without stopping shift)
        IconButton(
          onClick = {
            interactionNonce++
            onRestartCapture()
          },
          modifier = Modifier
            .size(40.dp)
            .testTag("overlay_bubble_restart_capture")
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = "Reiniciar captura",
            tint = OffWhiteText
          )
        }

        // Dismiss Acepta o Nel verdict overlay only (never touches DiDi or stops capture)
        if (state.isOfferOnScreen) {
          IconButton(
            onClick = {
              interactionNonce++
              onDismissVerdict()
            },
            modifier = Modifier
              .size(38.dp)
              .testTag("overlay_bubble_dismiss_verdict_expanded")
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Ocultar veredicto",
              tint = MutedGrayText
            )
          }
        }

        // Manual collapse button
        IconButton(
          onClick = { isCollapsed = true },
          modifier = Modifier
            .size(36.dp)
            .testTag("overlay_bubble_collapse")
        ) {
          Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = "Minimizar burbuja",
            tint = MutedGrayText
          )
        }
      }
    }
  }
}
