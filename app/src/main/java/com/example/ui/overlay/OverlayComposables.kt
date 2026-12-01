package com.example.ui.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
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
import kotlin.math.roundToInt

fun verdictColor(verdict: Verdict): Color = when (verdict) {
  Verdict.ACEPTA -> VerdictAceptaColor
  Verdict.MAS_O_MENOS -> VerdictMasOMenosColor
  Verdict.NEL -> VerdictNelColor
  Verdict.SIN_REGLA -> VerdictSinReglaColor
}

/**
 * Full-screen touch-passthrough border frame + compact top verdict banner.
 * Shown ONLY while a live offer is on screen. Hidden completely in idle state.
 */
@Composable
fun VerdictFrameOverlay(state: OverlayUiState) {
  if (!state.isShiftActive || !state.isOverlayFrameEnabled || !state.isOfferOnScreen) return

  val isDiscreetSinRegla = state.currentVerdict == Verdict.SIN_REGLA && !state.parsingFailed
  val frameColor by animateColorAsState(
    targetValue = verdictColor(state.currentVerdict),
    label = "verdictFrameColor"
  )

  if (isDiscreetSinRegla) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .border(width = 3.dp, color = frameColor.copy(alpha = 0.75f))
        .padding(top = 34.dp, start = 14.dp, end = 14.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = CharcoalBg.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, frameColor.copy(alpha = 0.8f)),
        shadowElevation = 4.dp,
        modifier = Modifier.align(Alignment.TopCenter)
      ) {
        Text(
          text = Verdict.SIN_REGLA.labelEs,
          color = frameColor,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
      }
    }
    return
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .border(width = 8.dp, color = frameColor)
      .padding(top = 34.dp, start = 14.dp, end = 14.dp)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = CharcoalBg.copy(alpha = 0.94f),
      border = BorderStroke(2.dp, frameColor),
      shadowElevation = 8.dp,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .widthIn(max = 420.dp)
        .fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(frameColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = state.currentVerdict.labelEs,
              color = frameColor,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            state.estimatedProfitMxn?.let { profit ->
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = frameColor.copy(alpha = 0.18f)
              ) {
                Text(
                  text = "Gan. $${profit.roundToInt()}",
                  color = OffWhiteText,
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = state.verdictReason,
          color = OffWhiteText.copy(alpha = 0.92f),
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

/**
 * Draggable floating bubble control:
 * - Shows live capture state (En espera vs Leyendo)
 * - Turns overlay frame ON/OFF
 * - Tapping opens the full app
 * - Never shows 'Acepté' / 'Rechacé' buttons or ads
 */
@Composable
fun FloatingControlBubble(
  state: OverlayUiState,
  onDrag: (Float, Float) -> Unit,
  onOpenApp: () -> Unit,
  onToggleOverlay: () -> Unit,
  onRestartCapture: () -> Unit,
  onToggleManualFallback: () -> Unit,
  onEvaluateManual: (fareMxn: Double, tripKm: Double, pickupMinutes: Int) -> Unit
) {
  val bubbleAccentColor by animateColorAsState(
    targetValue = if (state.isOverlayFrameEnabled) DiDiOrange else CharcoalBorder,
    label = "bubbleAccent"
  )
  val statusDotColor = when (state.captureActivityState) {
    CaptureActivityState.READING -> DiDiOrange
    CaptureActivityState.IDLE -> MutedGrayText
    CaptureActivityState.STOPPED -> CharcoalBorder
  }
  val statusPillBg = when (state.captureActivityState) {
    CaptureActivityState.READING -> DiDiOrange.copy(alpha = 0.18f)
    CaptureActivityState.IDLE, CaptureActivityState.STOPPED -> CharcoalBg
  }
  val statusTextColor = when (state.captureActivityState) {
    CaptureActivityState.READING -> OffWhiteText
    CaptureActivityState.IDLE, CaptureActivityState.STOPPED -> MutedGrayText
  }

  var isCollapsed by remember { mutableStateOf(false) }
  LaunchedEffect(state.captureActivityState, state.showManualFallbackSheet) {
    if (state.captureActivityState == CaptureActivityState.READING ||
      state.showManualFallbackSheet
    ) {
      isCollapsed = false
    }
  }

  Column(
    horizontalAlignment = Alignment.End,
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    if (isCollapsed && state.captureActivityState != CaptureActivityState.READING) {
      // Compact circular charcoal icon with orange accent when idle; tapping expands it
      Surface(
        shape = CircleShape,
        color = CharcoalSurface.copy(alpha = 0.96f),
        border = BorderStroke(2.dp, bubbleAccentColor),
        shadowElevation = 10.dp,
        modifier = Modifier
          .size(50.dp)
          .pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
              change.consume()
              onDrag(dragAmount.x, dragAmount.y)
            }
          }
          .clickable { isCollapsed = false }
          .testTag("overlay_bubble_collapsed")
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Icon(
            imageVector = Icons.Filled.TwoWheeler,
            contentDescription = "Expandir burbuja de Acepta o Nel",
            tint = DiDiOrange,
            modifier = Modifier.size(24.dp)
          )
          Box(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(6.dp)
              .size(8.dp)
              .clip(CircleShape)
              .background(statusDotColor)
          )
        }
      }
      return@Column
    }

    Surface(
      shape = RoundedCornerShape(28.dp),
      color = CharcoalSurface.copy(alpha = 0.96f),
      border = BorderStroke(2.dp, bubbleAccentColor),
      shadowElevation = 10.dp,
      modifier = Modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          onDrag(dragAmount.x, dragAmount.y)
        }
      }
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
            .clickable(onClick = onOpenApp)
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

        // Capture state pill (idle vs reading)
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
                .background(statusDotColor)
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
          onClick = onToggleOverlay,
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
          onClick = onRestartCapture,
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

        // Manual entry button
        IconButton(
          onClick = onToggleManualFallback,
          modifier = Modifier
            .size(40.dp)
            .testTag("overlay_bubble_manual")
        ) {
          Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = "Entrada manual de oferta",
            tint = OffWhiteText
          )
        }

        // Collapse button when not actively reading an offer
        if (state.captureActivityState != CaptureActivityState.READING) {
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

    // Manual entry card (only opens when user taps Edit button; never auto-blocks capture)
    AnimatedVisibility(visible = state.showManualFallbackSheet) {
      ManualOfferFallbackCard(
        parsingFailedMessage = null,
        onDismiss = onToggleManualFallback,
        onEvaluate = onEvaluateManual
      )
    }
  }
}

@Composable
private fun ManualOfferFallbackCard(
  parsingFailedMessage: String?,
  onDismiss: () -> Unit,
  onEvaluate: (fareMxn: Double, tripKm: Double, pickupMinutes: Int) -> Unit
) {
  var fareSlider by remember { mutableFloatStateOf(38f) }
  var kmSlider by remember { mutableFloatStateOf(5.0f) }
  var pickupMinutes by remember { mutableIntStateOf(4) }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = CharcoalSurface,
    border = BorderStroke(1.5.dp, if (parsingFailedMessage != null) DiDiOrange else CharcoalBorder),
    shadowElevation = 12.dp,
    modifier = Modifier.width(290.dp)
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = parsingFailedMessage ?: "Entrada manual de oferta",
          color = if (parsingFailedMessage != null) DiDiOrange else OffWhiteText,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = MutedGrayText)
        }
      }

      Spacer(Modifier.height(6.dp))

      Text(
        text = "Tarifa: $${fareSlider.roundToInt()} MXN",
        color = OffWhiteText,
        style = MaterialTheme.typography.labelLarge
      )
      Slider(
        value = fareSlider,
        onValueChange = { fareSlider = it },
        valueRange = 15f..250f,
        colors = SliderDefaults.colors(
          thumbColor = DiDiOrange,
          activeTrackColor = DiDiOrange,
          inactiveTrackColor = CharcoalBorder
        )
      )

      Text(
        text = "Distancia: ${String.format(java.util.Locale.US, "%.1f", kmSlider)} km",
        color = OffWhiteText,
        style = MaterialTheme.typography.labelLarge
      )
      Slider(
        value = kmSlider,
        onValueChange = { kmSlider = it },
        valueRange = 0.5f..25f,
        colors = SliderDefaults.colors(
          thumbColor = DiDiOrange,
          activeTrackColor = DiDiOrange,
          inactiveTrackColor = CharcoalBorder
        )
      )

      Text(
        text = "Recogida: $pickupMinutes min",
        color = OffWhiteText,
        style = MaterialTheme.typography.labelLarge
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(2, 4, 6, 10).forEach { min ->
          FilterChip(
            selected = pickupMinutes == min,
            onClick = { pickupMinutes = min },
            label = { Text("${min}m") }
          )
        }
      }

      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = onDismiss,
          border = BorderStroke(1.dp, CharcoalBorder),
          modifier = Modifier.weight(1f)
        ) {
          Text("Cerrar", color = OffWhiteText)
        }
        Button(
          onClick = {
            onEvaluate(
              fareSlider.roundToInt().toDouble(),
              ((kmSlider * 10.0).roundToInt() / 10.0),
              pickupMinutes
            )
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = DiDiOrange,
            contentColor = CharcoalBg
          ),
          modifier = Modifier.weight(1f)
        ) {
          Text("Evaluar", color = CharcoalBg, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
