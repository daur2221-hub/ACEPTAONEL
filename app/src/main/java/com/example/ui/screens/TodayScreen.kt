package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.DaySummaryEntity
import com.example.domain.model.CaptureMethod
import com.example.domain.model.DriverDecision
import com.example.domain.model.DriverProfile
import com.example.domain.model.RuleConfig
import com.example.service.OverlayUiState
import com.example.ui.components.VerdictBadge
import com.example.ui.components.formatMxn
import com.example.ui.overlay.verdictColor
import com.example.ui.viewmodel.OtaUiState
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

data class SystemPermissionsState(
  val notificationsGranted: Boolean,
  val overlayGranted: Boolean,
  val batteryOptimizationIgnored: Boolean,
  val accessibilityEnabled: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
  profile: DriverProfile,
  rules: RuleConfig,
  todaySummary: DaySummaryEntity?,
  overlayState: OverlayUiState,
  otaState: OtaUiState,
  rejectionStreak: Int,
  permissions: SystemPermissionsState,
  onStartShift: () -> Unit,
  onStopShift: () -> Unit,
  onStartOtaUpdate: () -> Unit,
  onDismissOtaBanner: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestOverlay: () -> Unit,
  onRequestBattery: () -> Unit,
  onRequestAccessibility: () -> Unit,
  onRecordDecision: (Long, DriverDecision) -> Unit
) {
  val scrollState = rememberScrollState()
  val coroutineScope = rememberCoroutineScope()
  var permissionsCardY by remember { mutableStateOf(0) }
  var showShiftDisclaimer by remember { mutableStateOf(false) }

  val gross = todaySummary?.grossMxn ?: 0.0
  val net = todaySummary?.netMxn ?: 0.0
  val trips = todaySummary?.tripsCount ?: 0
  val goal = profile.dailyNetGoalMxn.coerceAtLeast(1.0)
  val progress = (net / goal).toFloat().coerceIn(0f, 1f)
  val activeMethod = if (overlayState.isShiftActive) overlayState.activeCaptureMethod else profile.captureMethod
  val missingPermissions = listOfNotNull(
    if (!permissions.notificationsGranted) "Notificaciones" else null,
    if (!permissions.overlayGranted) "Mostrar sobre otras apps" else null,
    if (!permissions.batteryOptimizationIgnored) "Batería sin optimización" else null
  )

  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(scrollState)
      .padding(horizontal = 16.dp, vertical = 12.dp)
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
    ) {
      if (BuildConfig.ENABLE_OTA_UPDATER &&
        otaState.availableUpdate != null &&
        otaState.dismissedBannerForCode != otaState.availableUpdate.versionCode
      ) {
        val update = otaState.availableUpdate
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_ota_update_banner")
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Nueva versión disponible",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = "Versión ${update.versionName} (código ${update.versionCode})",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            if (otaState.needsInstallPermission) {
              Text(
                text = "Permite 'Instalar apps desconocidas' para Acepta o Nel una sola vez para completar la actualización.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
              )
            }
            if (otaState.isDownloading) {
              LinearProgressIndicator(
                progress = { (otaState.downloadProgress ?: 0) / 100f },
                modifier = Modifier.fillMaxWidth()
              )
              Text(
                text = "Descargando${otaState.downloadProgress?.let { " $it%" } ?: "..."}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            otaState.errorMessage?.let { err ->
              Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
              )
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              OutlinedButton(
                onClick = onDismissOtaBanner,
                enabled = !otaState.isDownloading,
                modifier = Modifier.weight(1f)
              ) {
                Text("Después")
              }
              Button(
                onClick = onStartOtaUpdate,
                enabled = !otaState.isDownloading,
                modifier = Modifier
                  .weight(1f)
                  .testTag("today_ota_update_button")
              ) {
                Text(if (otaState.needsInstallPermission) "Permitir" else "Actualizar")
              }
            }
          }
        }
      }

      if (missingPermissions.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_missing_permissions_reminder")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
              )
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = "Faltan ${missingPermissions.size} permiso(s) recomendado(s)",
                  style = MaterialTheme.typography.titleSmall
                )
                Text(
                  text = missingPermissions.joinToString(" · "),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            TextButton(
              onClick = {
                coroutineScope.launch {
                  scrollState.animateScrollTo(permissionsCardY)
                }
              }
            ) {
              Text("Revisar")
            }
          }
        }
      }
      // Greeting & Moto Hero Card
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "¡Qué onda, ${profile.driverName.ifBlank { "Repartidor" }}!",
                style = MaterialTheme.typography.headlineMedium
              )
              Spacer(Modifier.height(4.dp))
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Filled.TwoWheeler,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = "${profile.motorcycleMakeModel.ifBlank { "Motocicleta" }} · $${String.format(Locale.US, "%.2f", profile.estimatedCostPerKm)}/km",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (overlayState.isShiftActive) {
                MaterialTheme.colorScheme.primaryContainer
              } else {
                MaterialTheme.colorScheme.surfaceVariant
              }
            ) {
              Text(
                text = if (overlayState.isShiftActive) "EN TURNO" else "EN PAUSA",
                style = MaterialTheme.typography.labelMedium,
                color = if (overlayState.isShiftActive) {
                  MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              )
            }
          }

          Spacer(Modifier.height(14.dp))

          // Start / Stop Shift Primary Action
          if (overlayState.isShiftActive) {
            Button(
              onClick = onStopShift,
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("stop_shift_button")
            ) {
              Icon(Icons.Filled.Stop, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Detener turno", style = MaterialTheme.typography.titleMedium)
            }
          } else {
            Button(
              onClick = { showShiftDisclaimer = true },
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("start_shift_button")
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Iniciar turno y minimizar a burbuja", style = MaterialTheme.typography.titleMedium)
            }
          }

          Spacer(Modifier.height(8.dp))
          Text(
            text = "Método: ${activeMethod.labelEs} · ${overlayState.captureStatusText}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      // Live Gross / Net vs Daily Goal Card
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text("Progreso de hoy vs meta", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "${(progress * 100).roundToInt()}%",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary
            )
          }
          Spacer(Modifier.height(8.dp))
          LinearProgressIndicator(
            progress = { progress },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outline,
            modifier = Modifier
              .fillMaxWidth()
              .height(10.dp)
          )
          Spacer(Modifier.height(12.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            MetricMiniTile(
              label = "Bruto hoy",
              value = formatMxn(gross),
              modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
              label = "Neto hoy",
              value = formatMxn(net),
              subValue = "Meta ${formatMxn(goal)}",
              modifier = Modifier.weight(1f)
            )
          }
          Spacer(Modifier.height(10.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            MetricMiniTile(
              label = "Viajes",
              value = "$trips",
              modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
              label = "Racha rechazos",
              value = if (rules.rejectionStreakEnabled) {
                "$rejectionStreak / ${rules.maxConsecutiveRejections}"
              } else {
                "$rejectionStreak"
              },
              subValue = if (rules.rejectionStreakEnabled) {
                "3ra ≥ $${rules.streakOverrideMinFareMxn.roundToInt()}"
              } else {
                "Regla opcional"
              },
              modifier = Modifier.weight(1f)
            )
          }
        }
      }

      // Last Offer Verdict Card
      if (overlayState.lastOffer != null && overlayState.lastDecision != null) {
        val verdict = overlayState.lastDecision.verdict
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(2.dp, verdictColor(verdict)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Última oferta evaluada", style = MaterialTheme.typography.titleMedium)
              VerdictBadge(verdict = verdict)
            }
            Spacer(Modifier.height(6.dp))
            val lastOffer = overlayState.lastOffer
            val lastDecision = overlayState.lastDecision
            val kmLabel = if (lastOffer.tripKm > 0.0) {
              "${String.format(Locale.US, "%.1f", lastOffer.tripKm)} km"
            } else {
              "km no disponible"
            }
            val perKmLabel = lastDecision.effectivePerKmMxn?.let {
              "$${String.format(Locale.US, "%.1f", it)}/km"
            } ?: "$/km no disponible"
            val profitLabel = lastDecision.estimatedProfitMxn?.let {
              "Ganancia est. ${formatMxn(it)}"
            } ?: "Ganancia no disponible"
            Text(
              text = "${formatMxn(lastOffer.fareMxn)} · $kmLabel · $perKmLabel · $profitLabel",
              style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = overlayState.lastDecision.reason,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            overlayState.lastOfferId?.let { id ->
              var selectedDecision by remember(id) { mutableStateOf<DriverDecision?>(null) }
              Spacer(Modifier.height(10.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    if (selectedDecision == null) {
                      selectedDecision = DriverDecision.ACCEPTED
                      onRecordDecision(id, DriverDecision.ACCEPTED)
                    }
                  },
                  enabled = selectedDecision == null,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("today_mark_accepted_button")
                ) {
                  Text(if (selectedDecision == DriverDecision.ACCEPTED) "Aceptada" else "Marcar aceptada")
                }
                OutlinedButton(
                  onClick = {
                    if (selectedDecision == null) {
                      selectedDecision = DriverDecision.REJECTED
                      onRecordDecision(id, DriverDecision.REJECTED)
                    }
                  },
                  enabled = selectedDecision == null,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("today_mark_rejected_button")
                ) {
                  Text(if (selectedDecision == DriverDecision.REJECTED) "Rechazada" else "Marcar rechazada")
                }
              }
            }
          }
        }
      }

      // System Permissions Checklist
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
          .fillMaxWidth()
          .onGloballyPositioned { coords ->
            permissionsCardY = coords.positionInParent().y.roundToInt()
          }
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(16.dp)
        ) {
          Text("Permisos del sistema requeridos", style = MaterialTheme.typography.titleMedium)
          PermissionRow(
            title = "Notificaciones de turno activo",
            granted = permissions.notificationsGranted,
            icon = Icons.Filled.NotificationsActive,
            onClick = onRequestNotifications
          )
          PermissionRow(
            title = "Mostrar sobre otras apps (marco y burbuja)",
            granted = permissions.overlayGranted,
            icon = Icons.Filled.Layers,
            onClick = onRequestOverlay
          )
          PermissionRow(
            title = "Batería sin optimización",
            granted = permissions.batteryOptimizationIgnored,
            icon = Icons.Filled.BatteryChargingFull,
            onClick = onRequestBattery
          )
          if (BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK &&
            (profile.captureMethod == CaptureMethod.ACCESSIBILITY_FALLBACK || permissions.accessibilityEnabled)
          ) {
            PermissionRow(
              title = "Lectura por Accesibilidad (solo prueba privada)",
              granted = permissions.accessibilityEnabled,
              icon = Icons.Filled.Layers,
              onClick = onRequestAccessibility
            )
          }
        }
      }
    }
  }

  if (showShiftDisclaimer) {
    AlertDialog(
      onDismissRequest = { showShiftDisclaimer = false },
      title = { Text("Aviso de beta cerrada") },
      text = {
        Text(
          "Acepta o Nel está en beta cerrada y puede presentar fallas de lectura o cálculo.\n\n" +
            "Tú eres el único responsable de decidir si aceptas o rechazas cada viaje en DiDi."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showShiftDisclaimer = false
            onStartShift()
          },
          modifier = Modifier.testTag("shift_disclaimer_accept_button")
        ) {
          Text("Entendido, iniciar captura")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showShiftDisclaimer = false },
          modifier = Modifier.testTag("shift_disclaimer_cancel_button")
        ) {
          Text("Cancelar")
        }
      },
      modifier = Modifier.testTag("shift_disclaimer_dialog")
    )
  }
}

@Composable
private fun MetricMiniTile(
  label: String,
  value: String,
  subValue: String? = null,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
      )
      if (subValue != null) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = subValue,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun PermissionRow(
  title: String,
  granted: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f)
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(text = title, style = MaterialTheme.typography.bodyMedium)
      }
      Spacer(Modifier.width(8.dp))
      Icon(
        imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
        contentDescription = if (granted) "Activo" else "Pendiente",
        tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}
