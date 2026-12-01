package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.domain.model.DriverProfile
import com.example.domain.model.FareBandRule
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import com.example.ota.OtaChannel
import com.example.ota.OtaChannelDefaults
import com.example.service.OverlayUiState
import com.example.ui.components.DriverDisclaimerCard
import com.example.ui.components.SliderWithValue
import com.example.ui.viewmodel.OtaUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun CollapsibleSettingsSection(
  title: String,
  summary: String,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  testTag: String,
  content: @Composable () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggleExpand)
          .padding(16.dp)
          .testTag(testTag)
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
          )
          if (!expanded && summary.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
              text = summary,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = if (expanded) "Contraer" else "Expandir",
          tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      AnimatedVisibility(visible = expanded) {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          content()
        }
      }
    }
  }
}

@Composable
fun CollapsibleSubSection(
  title: String,
  summary: String,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  testTag: String,
  content: @Composable () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggleExpand)
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag(testTag)
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
          )
          if (!expanded && summary.isNotBlank()) {
            Text(
              text = summary,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = if (expanded) "Contraer" else "Expandir",
          tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      AnimatedVisibility(visible = expanded) {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          content()
        }
      }
    }
  }
}

@Composable
fun CompactRuleSliderRow(
  title: String,
  subtitle: String,
  valueText: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  value: Float,
  onValueChange: (Float) -> Unit,
  valueRange: ClosedFloatingPointRange<Float>,
  steps: Int = 0,
  testTag: String
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (checked) 1f else 0.45f)
      ) {
        Text(
          text = if (checked) valueText else "Apagada",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
      }
      Spacer(Modifier.width(8.dp))
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
          checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
          checkedTrackColor = MaterialTheme.colorScheme.primary,
          uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
          uncheckedTrackColor = MaterialTheme.colorScheme.background,
          uncheckedBorderColor = MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.testTag(testTag)
      )
    }
    if (checked) {
      Slider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        colors = SliderDefaults.colors(
          thumbColor = MaterialTheme.colorScheme.primary,
          activeTrackColor = MaterialTheme.colorScheme.primary,
          inactiveTrackColor = MaterialTheme.colorScheme.outline
        )
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutAndOtaSubsection(
  profile: DriverProfile,
  otaState: OtaUiState,
  onSaveProfile: (DriverProfile) -> Unit,
  onCheckOtaUpdates: () -> Unit,
  onStartOtaUpdate: () -> Unit
) {
  val context = LocalContext.current
  val (appVersionName, appVersionCode) = remember(context) {
    runCatching {
      val info = context.packageManager.getPackageInfo(context.packageName, 0)
      val name = info.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
      val code = PackageInfoCompat.getLongVersionCode(info).toInt().takeIf { it > 0 }
        ?: BuildConfig.VERSION_CODE
      name to code
    }.getOrDefault(BuildConfig.VERSION_NAME to BuildConfig.VERSION_CODE)
  }
  val selectedChannel = OtaChannelDefaults.channelFromUrl(profile.otaUpdateUrl)

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(12.dp)
    ) {
      Text("Acerca de", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Text("Acepta o Nel", style = MaterialTheme.typography.titleSmall)
      Text(
        text = "Versión $appVersionName · beta cerrada",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("settings_about_version_name")
      )
      val channelText = if (BuildConfig.ENABLE_OTA_UPDATER) {
        " · ${selectedChannel.labelEs}"
      } else {
        ""
      }
      Text(
        text = "Código $appVersionCode$channelText",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("settings_about_version_code")
      )

      if (BuildConfig.ENABLE_OTA_UPDATER) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Text("Actualizaciones (APK directo)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = selectedChannel == OtaChannel.TEST,
            onClick = { onSaveProfile(profile.copy(otaUpdateUrl = OtaChannel.TEST.fixedUrl)) },
            label = { Text(OtaChannel.TEST.labelEs) }
          )
          FilterChip(
            selected = selectedChannel == OtaChannel.STABLE,
            onClick = { onSaveProfile(profile.copy(otaUpdateUrl = OtaChannel.STABLE.fixedUrl)) },
            label = { Text(OtaChannel.STABLE.labelEs) }
          )
        }
        OutlinedButton(
          onClick = onCheckOtaUpdates,
          enabled = !otaState.isChecking && !otaState.isDownloading,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_check_ota_button")
        ) {
          Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (otaState.isChecking) "Buscando..." else "Buscar actualización")
        }
        otaState.statusMessage?.let { msg ->
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
          )
        }
        otaState.errorMessage?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
        if (otaState.isDownloading) {
          LinearProgressIndicator(
            progress = { (otaState.downloadProgress ?: 0) / 100f },
            modifier = Modifier.fillMaxWidth()
          )
        }
        if (otaState.availableUpdate != null) {
          Button(
            onClick = onStartOtaUpdate,
            enabled = !otaState.isDownloading,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              if (otaState.needsInstallPermission) {
                "Permitir instalar apps desconocidas"
              } else {
                "Actualizar a v${otaState.availableUpdate.versionName}"
              }
            )
          }
        }
      }

      DriverDisclaimerCard(modifier = Modifier.testTag("settings_about_disclaimer_card"))
    }
  }
}

@Composable
fun DebugDiagnosticsSubsection(
  overlayState: OverlayUiState,
  onOpenOcrSimulator: () -> Unit,
  onCopyLog: () -> Unit
) {
  var showRawOcrText by remember { mutableStateOf(false) }

  val timeLabel = overlayState.lastRawOcrTimestamp?.let {
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(it))
  } ?: "--:--:--"

  Text(
    text = "Estado: ${overlayState.captureActivityState.labelEs} · ${overlayState.lastCaptureSource.ifBlank { "Sin fuente" }} ($timeLabel)",
    style = MaterialTheme.typography.labelLarge
  )
  Text(
    text = overlayState.lastParseStatusText,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
  )

  overlayState.lastOffer?.let { offer ->
    val verdictText = overlayState.lastDecision?.let {
      "${it.verdict.labelEs}: ${it.reason}"
    } ?: "Sin veredicto"
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.background,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(10.dp)
      ) {
        Text(
          text = "Campos leídos",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary
        )
        Text(
          text = "Tarifa: $${String.format(Locale.US, "%.2f", offer.fareMxn)} | Recogida: ${offer.pickupMinutes ?: "-"} min / ${offer.pickupKm ?: "-"} km | Viaje: ${offer.tripMinutes ?: "-"} min / ${String.format(Locale.US, "%.1f", offer.tripKm)} km",
          style = MaterialTheme.typography.labelSmall
        )
        Text(
          text = "Destino: ${offer.destinationZone ?: "s/d"}${if (offer.isRiskZone) " [Zona de riesgo]" else ""}",
          style = MaterialTheme.typography.labelSmall
        )
        Text(
          text = "Veredicto: $verdictText",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }

  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    OutlinedButton(
      onClick = { showRawOcrText = !showRawOcrText },
      modifier = Modifier.weight(1f)
    ) {
      Icon(
        imageVector = if (showRawOcrText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
        contentDescription = null,
        modifier = Modifier.size(16.dp)
      )
      Spacer(Modifier.width(6.dp))
      Text(if (showRawOcrText) "Ocultar" else "Ver texto")
    }
    OutlinedButton(
      onClick = onOpenOcrSimulator,
      modifier = Modifier
        .weight(1f)
        .testTag("settings_simulate_ocr_button")
    ) {
      Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("Probar lectura")
    }
  }

  if (showRawOcrText) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.background,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth()
    ) {
      Text(
        text = overlayState.lastRawOcrText.ifBlank {
          "(Todavía no se ha capturado texto en este turno)"
        },
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
          .padding(10.dp)
          .testTag("settings_raw_ocr_text")
      )
    }
  }

  Button(
    onClick = onCopyLog,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("settings_copy_log_button")
  ) {
    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
    Spacer(Modifier.width(6.dp))
    Text("Copiar registro")
  }
}

@Composable
fun SimulateOcrDialog(
  onDismiss: () -> Unit,
  onSimulate: (String) -> Unit
) {
  var rawText by remember {
    mutableStateOf(
      """
      Moto
      88.60
      3.22 de tarifa base dinámica
      5.00 · 10 viajes
      6 min (1.8 km)
      Av. Insurgentes Sur 1234, Del Valle
      28 min (14.4 km)
      Tlalnepantla de Baz
      Zona de riesgo
      Aceptar
      """.trimIndent()
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Probar lectura OCR") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Pega el texto exacto de una pantalla de DiDi para validar qué lee el analizador.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
          value = rawText,
          onValueChange = { rawText = it },
          label = { Text("Texto de oferta DiDi") },
          minLines = 5,
          maxLines = 9,
          modifier = Modifier.fillMaxWidth()
        )
      }
    },
    confirmButton = {
      Button(onClick = { onSimulate(rawText) }) {
        Text("Probar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancelar")
      }
    }
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddFareBandDialog(
  onDismiss: () -> Unit,
  onAdd: (FareBandRule) -> Unit
) {
  var name by remember { mutableStateOf("Banda personalizada") }
  var minFare by remember { mutableFloatStateOf(35f) }
  var maxFare by remember { mutableFloatStateOf(55f) }
  var useKmFilter by remember { mutableStateOf(false) }
  var minKm by remember { mutableFloatStateOf(2f) }
  var maxKm by remember { mutableFloatStateOf(8f) }
  var maxPickupMin by remember { mutableStateOf<Int?>(null) }
  var targetVerdict by remember { mutableStateOf(Verdict.ACEPTA) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nueva banda de tarifa") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.verticalScroll(rememberScrollState())
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Nombre de la banda") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        SliderWithValue(
          label = "Tarifa mínima",
          valueText = "$${minFare.roundToInt()} MXN",
          value = minFare,
          onValueChange = {
            minFare = it
            if (maxFare < it) maxFare = it
          },
          valueRange = 15f..150f
        )
        SliderWithValue(
          label = "Tarifa máxima",
          valueText = "$${maxFare.roundToInt()} MXN",
          value = maxFare,
          onValueChange = {
            maxFare = it
            if (minFare > it) minFare = it
          },
          valueRange = 15f..200f
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Filtrar por distancia (km)")
          Switch(checked = useKmFilter, onCheckedChange = { useKmFilter = it })
        }
        if (useKmFilter) {
          SliderWithValue(
            label = "Km mínimos",
            valueText = "${minKm.roundToInt()} km",
            value = minKm,
            onValueChange = {
              minKm = it
              if (maxKm < it) maxKm = it
            },
            valueRange = 1f..20f
          )
          SliderWithValue(
            label = "Km máximos",
            valueText = "${maxKm.roundToInt()} km",
            value = maxKm,
            onValueChange = {
              maxKm = it
              if (minKm > it) minKm = it
            },
            valueRange = 1f..25f
          )
        }
        Text("Recogida máxima (opcional)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = maxPickupMin == null,
            onClick = { maxPickupMin = null },
            label = { Text("Sin límite") }
          )
          listOf(3, 5, 7, 10).forEach { min ->
            FilterChip(
              selected = maxPickupMin == min,
              onClick = { maxPickupMin = min },
              label = { Text("< $min min") }
            )
          }
        }
        Text("Veredicto de la banda", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(Verdict.ACEPTA, Verdict.MAS_O_MENOS, Verdict.NEL).forEach { v ->
            FilterChip(
              selected = targetVerdict == v,
              onClick = { targetVerdict = v },
              label = { Text(v.labelEs) }
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = {
        onAdd(
          FareBandRule(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Banda" },
            enabled = true,
            minFareMxn = minFare.roundToInt().toDouble(),
            maxFareMxn = maxFare.roundToInt().toDouble(),
            minKm = if (useKmFilter) minKm.roundToInt().toDouble() else null,
            maxKm = if (useKmFilter) maxKm.roundToInt().toDouble() else null,
            maxPickupMinutes = maxPickupMin,
            targetVerdict = targetVerdict
          )
        )
      }) {
        Text("Agregar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancelar")
      }
    }
  )
}

fun sampleExampleBands(): List<FareBandRule> = listOf(
  FareBandRule(
    id = "band_45_55",
    name = "Banda $45-55 (5-8 km)",
    enabled = true,
    minFareMxn = 45.0,
    maxFareMxn = 55.0,
    minKm = 5.0,
    maxKm = 8.0,
    maxPickupMinutes = 7,
    targetVerdict = Verdict.ACEPTA
  ),
  FareBandRule(
    id = "band_35_44",
    name = "Banda $35-44",
    enabled = true,
    minFareMxn = 35.0,
    maxFareMxn = 44.0,
    targetVerdict = Verdict.ACEPTA
  ),
  FareBandRule(
    id = "band_18_25",
    name = "Banda $18-25 rápida",
    enabled = true,
    minFareMxn = 18.0,
    maxFareMxn = 25.0,
    maxPickupMinutes = 3,
    targetVerdict = Verdict.MAS_O_MENOS
  )
)

fun buildRulesSummary(rules: RuleConfig): String {
  val hourly = if (rules.minHourlyEnabled) "$${rules.minHourlyMxn.roundToInt()}/h" else "$/h OFF"
  val perKm = if (rules.minPerKmEnabled) "$${String.format(Locale.US, "%.1f", rules.minPerKmMxn)}/km" else "$/km OFF"
  val fare = if (rules.minFareEnabled) "mín $${rules.minFareMxn.roundToInt()}" else "Sin mínimo"
  val pickup = if (!rules.maxPickupEnabled) {
    "recogida OFF"
  } else {
    "recogida máx"
  }
  return "$hourly · $perKm · $fare · $pickup"
}
