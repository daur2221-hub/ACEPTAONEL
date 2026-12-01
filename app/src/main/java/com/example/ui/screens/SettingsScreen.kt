package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.BillingPlaceholderManager
import com.example.domain.model.CaptureMethod
import com.example.domain.model.DriverProfile
import com.example.domain.model.PickupLimitMode
import com.example.domain.model.RealSpeedStats
import com.example.domain.model.RegexConfig
import com.example.domain.model.RuleConfig
import com.example.service.OverlayUiState
import com.example.ui.components.AvoidZoneChipSelector
import com.example.ui.components.MinPerKmSuggestionBanner
import com.example.ui.components.RuleToggleHeader
import com.example.ui.components.SliderWithValue
import com.example.ui.components.VerdictBadge
import com.example.ui.viewmodel.OtaUiState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  profile: DriverProfile,
  rules: RuleConfig,
  regexConfig: RegexConfig,
  overlayState: OverlayUiState,
  realSpeedStats: RealSpeedStats,
  suggestedMinPerKm: Double?,
  otaState: OtaUiState,
  onSaveProfile: (DriverProfile) -> Unit,
  onSaveRules: (RuleConfig) -> Unit,
  onSaveRegex: (RegexConfig) -> Unit,
  onApplySuggestedMinPerKm: (Double) -> Unit,
  onSimulateOcrText: (String) -> Unit,
  onCheckOtaUpdates: () -> Unit,
  onStartOtaUpdate: () -> Unit,
  onCopyLog: () -> Unit,
  onPurchaseRemoveAds: () -> Unit,
  onReopenWizard: () -> Unit
) {
  // Section 1 open by default; sections 2-5 closed by default
  var motoSectionExpanded by remember { mutableStateOf(true) }
  var rulesSectionExpanded by remember { mutableStateOf(false) }
  var zonesSectionExpanded by remember { mutableStateOf(false) }
  var captureSectionExpanded by remember { mutableStateOf(false) }
  var appSectionExpanded by remember { mutableStateOf(false) }

  // Nested sub-sections (closed by default)
  var advancedRulesExpanded by remember { mutableStateOf(false) }
  var streakExpanded by remember { mutableStateOf(false) }
  var fareBandsExpanded by remember { mutableStateOf(false) }
  var regexExpanded by remember { mutableStateOf(false) }
  var debugExpanded by remember { mutableStateOf(false) }

  var showAddBandDialog by remember { mutableStateOf(false) }
  var showSimulateOcrDialog by remember { mutableStateOf(false) }
  var showReopenWizardConfirm by remember { mutableStateOf(false) }
  var suggestionDismissed by remember { mutableStateOf(false) }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 12.dp)
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .widthIn(max = 600.dp)
        .fillMaxWidth()
    ) {
      // 1. Mi moto y mi día (open by default)
      val motoSummary = "${profile.motorcycleMakeModel.ifBlank { "Moto" }} · $${String.format(Locale.US, "%.2f", profile.estimatedCostPerKm)}/km · Meta $${profile.dailyNetGoalMxn.roundToInt()} (${profile.dailyWorkHours}h)"
      CollapsibleSettingsSection(
        title = "Mi moto y mi día",
        summary = motoSummary,
        expanded = motoSectionExpanded,
        onToggleExpand = { motoSectionExpanded = !motoSectionExpanded },
        testTag = "settings_section_moto"
      ) {
        OutlinedTextField(
          value = profile.driverName,
          onValueChange = { onSaveProfile(profile.copy(driverName = it)) },
          label = { Text("Nombre del conductor") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = profile.motorcycleMakeModel,
          onValueChange = { onSaveProfile(profile.copy(motorcycleMakeModel = it)) },
          label = { Text("Vehículo (marca y modelo)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        SliderWithValue(
          label = "Rendimiento de gasolina",
          valueText = "${profile.kmPerLiter.roundToInt()} km/l",
          value = profile.kmPerLiter.toFloat(),
          onValueChange = { onSaveProfile(profile.copy(kmPerLiter = it.roundToInt().toDouble())) },
          valueRange = 15f..60f
        )
        SliderWithValue(
          label = "Precio por litro",
          valueText = "$${String.format(Locale.US, "%.1f", profile.gasPricePerLiterMxn)} MXN/L",
          value = profile.gasPricePerLiterMxn.toFloat(),
          onValueChange = {
            val rounded = (it * 2f).roundToInt() / 2.0
            onSaveProfile(profile.copy(gasPricePerKmOrLiter = rounded))
          },
          valueRange = 18f..30f
        )
        Text(
          text = "Costo por km calculado: $${String.format(Locale.US, "%.2f", profile.estimatedCostPerKm)} MXN/km",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SliderWithValue(
          label = "Meta neta diaria",
          valueText = "$${profile.dailyNetGoalMxn.roundToInt()} MXN",
          value = profile.dailyNetGoalMxn.toFloat(),
          onValueChange = {
            val snapped = ((it / 50f).roundToInt() * 50).toDouble()
            onSaveProfile(profile.copy(dailyNetGoalMxn = snapped))
          },
          valueRange = 200f..2000f
        )
        SliderWithValue(
          label = "Horas de turno",
          valueText = "${profile.dailyWorkHours} h",
          value = profile.dailyWorkHours.toFloat(),
          onValueChange = { onSaveProfile(profile.copy(dailyWorkHours = it.roundToInt())) },
          valueRange = 2f..14f
        )

        if (suggestedMinPerKm != null &&
          realSpeedStats.measuredSpeedKmh != null &&
          !suggestionDismissed &&
          abs(suggestedMinPerKm - rules.minPerKmMxn) >= 0.1
        ) {
          MinPerKmSuggestionBanner(
            costPerKmMxn = profile.estimatedCostPerKm,
            netPerHourMxn = profile.estimatedHourlyGoal,
            measuredSpeedKmh = realSpeedStats.measuredSpeedKmh,
            totalTrips = realSpeedStats.totalTrips,
            currentMinPerKmMxn = rules.minPerKmMxn,
            suggestedMinPerKmMxn = suggestedMinPerKm,
            onAcceptSuggested = {
              onApplySuggestedMinPerKm(suggestedMinPerKm)
              suggestionDismissed = true
            },
            onKeepCurrent = { suggestionDismissed = true }
          )
        }
      }

      // 2. Mis reglas (closed by default)
      CollapsibleSettingsSection(
        title = "Mis reglas",
        summary = buildRulesSummary(rules),
        expanded = rulesSectionExpanded,
        onToggleExpand = { rulesSectionExpanded = !rulesSectionExpanded },
        testTag = "settings_section_rules"
      ) {
        CompactRuleSliderRow(
          title = "Mínimo $ por hora netos",
          subtitle = "Aplica cuando DiDi muestra duración del viaje",
          valueText = "$${rules.minHourlyMxn.roundToInt()}/h",
          checked = rules.minHourlyEnabled,
          onCheckedChange = { onSaveRules(rules.copy(minHourlyEnabled = it)) },
          value = rules.minHourlyMxn.toFloat(),
          onValueChange = {
            val snapped = ((it / 5f).roundToInt() * 5).toDouble()
            onSaveRules(rules.copy(minHourlyMxn = snapped))
          },
          valueRange = 40f..350f,
          testTag = "rule_toggle_min_hourly"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        CompactRuleSliderRow(
          title = "Mínimo $ por km",
          subtitle = "Tarifa mínima por km del viaje",
          valueText = "$${String.format(Locale.US, "%.1f", rules.minPerKmMxn)}/km",
          checked = rules.minPerKmEnabled,
          onCheckedChange = { onSaveRules(rules.copy(minPerKmEnabled = it)) },
          value = rules.minPerKmMxn.toFloat(),
          onValueChange = {
            val snapped = (it * 2f).roundToInt() / 2.0
            onSaveRules(rules.copy(minPerKmMxn = snapped))
          },
          valueRange = 3f..20f,
          testTag = "rule_toggle_min_km"
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Tarifa mínima with "Sin mínimo" at leftmost end of slider
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
              Text("Tarifa mínima", style = MaterialTheme.typography.titleMedium)
              Text(
                text = if (rules.minFareEnabled) {
                  "Rechaza viajes debajo de $${rules.minFareMxn.roundToInt()} MXN"
                } else {
                  "Sin mínimo (deciden las demás reglas)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (rules.minFareEnabled) 1f else 0.55f)
            ) {
              Text(
                text = if (rules.minFareEnabled) "$${rules.minFareMxn.roundToInt()} MXN" else "Sin mínimo",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
            Switch(
              checked = rules.minFareEnabled,
              onCheckedChange = { onSaveRules(rules.copy(minFareEnabled = it)) },
              colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.background,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
              ),
              modifier = Modifier
                .padding(start = 8.dp)
                .testTag("rule_toggle_min_fare")
            )
          }
          val fareSliderPos = if (rules.minFareEnabled) rules.minFareMxn.toFloat().coerceIn(10f, 60f) else 9f
          Slider(
            value = fareSliderPos,
            onValueChange = { raw ->
              val snapped = raw.roundToInt()
              if (snapped <= 9) {
                onSaveRules(rules.copy(minFareEnabled = false))
              } else {
                onSaveRules(rules.copy(minFareEnabled = true, minFareMxn = snapped.toDouble()))
              }
            },
            valueRange = 9f..60f,
            steps = 50,
            colors = SliderDefaults.colors(
              thumbColor = MaterialTheme.colorScheme.primary,
              activeTrackColor = MaterialTheme.colorScheme.primary,
              inactiveTrackColor = MaterialTheme.colorScheme.outline
            )
          )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Recogida máxima
        RuleToggleHeader(
          title = "Recogida máxima",
          subtitle = "Límite en km o minutos para llegar al pasajero",
          checked = rules.maxPickupEnabled,
          onCheckedChange = { onSaveRules(rules.copy(maxPickupEnabled = it)) },
          testTag = "rule_toggle_max_pickup"
        )
        if (rules.maxPickupEnabled) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickupLimitMode.entries.forEach { mode ->
              FilterChip(
                selected = rules.maxPickupMode == mode,
                onClick = { onSaveRules(rules.copy(maxPickupMode = mode)) },
                label = { Text(mode.labelEs) }
              )
            }
          }
          if (rules.maxPickupMode == PickupLimitMode.KM) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(2.0, 3.0, 4.0, 5.0).forEach { km ->
                FilterChip(
                  selected = rules.maxPickupKm == km,
                  onClick = { onSaveRules(rules.copy(maxPickupKm = km)) },
                  label = { Text("${km.toInt()} km") }
                )
              }
            }
          } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(3, 5, 7, 10, 15).forEach { min ->
                FilterChip(
                  selected = rules.maxPickupMinutes == min,
                  onClick = { onSaveRules(rules.copy(maxPickupMinutes = min)) },
                  label = { Text("$min min") }
                )
              }
            }
          }
        }

        // Subsección colapsable: Reglas avanzadas (cerrada y apagadas por defecto)
        val activeAdvancedCount = listOf(
          rules.maxTripTimeEnabled,
          rules.minProfitEnabled,
          rules.maxTripDistanceEnabled
        ).count { it }
        CollapsibleSubSection(
          title = "Reglas avanzadas",
          summary = if (activeAdvancedCount == 0) {
            "Tiempo máx, ganancia mín y distancia máx (apagadas)"
          } else {
            "$activeAdvancedCount regla(s) avanzada(s) activa(s)"
          },
          expanded = advancedRulesExpanded,
          onToggleExpand = { advancedRulesExpanded = !advancedRulesExpanded },
          testTag = "settings_subsection_advanced_rules"
        ) {
          RuleToggleHeader(
            title = "Tiempo máximo de viaje",
            subtitle = "Duración total máxima del viaje",
            checked = rules.maxTripTimeEnabled,
            onCheckedChange = { onSaveRules(rules.copy(maxTripTimeEnabled = it)) },
            testTag = "rule_toggle_max_trip_time"
          )
          if (rules.maxTripTimeEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(15, 20, 30).forEach { min ->
                FilterChip(
                  selected = rules.maxTripMinutes == min,
                  onClick = { onSaveRules(rules.copy(maxTripMinutes = min)) },
                  label = { Text("$min min") }
                )
              }
            }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)

          RuleToggleHeader(
            title = "Ganancia mínima por viaje",
            subtitle = if (rules.minProfitMxn == null) {
              "Sin valor definido"
            } else {
              "Mínimo $${rules.minProfitMxn.roundToInt()} MXN libres"
            },
            checked = rules.minProfitEnabled,
            onCheckedChange = { onSaveRules(rules.copy(minProfitEnabled = it)) },
            testTag = "rule_toggle_min_profit"
          )
          if (rules.minProfitEnabled) {
            val sliderProfit = (rules.minProfitMxn ?: 20.0).toFloat()
            SliderWithValue(
              label = "Ganancia neta mínima",
              valueText = if (rules.minProfitMxn == null) "Sin fijar" else "$${rules.minProfitMxn.roundToInt()} MXN",
              value = sliderProfit,
              onValueChange = { onSaveRules(rules.copy(minProfitMxn = it.roundToInt().toDouble())) },
              valueRange = 5f..100f
            )
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)

          RuleToggleHeader(
            title = "Distancia máxima del viaje",
            subtitle = if (rules.maxTripDistanceKm == null) {
              "Sin valor definido"
            } else {
              "Máximo ${String.format(Locale.US, "%.1f", rules.maxTripDistanceKm)} km"
            },
            checked = rules.maxTripDistanceEnabled,
            onCheckedChange = { onSaveRules(rules.copy(maxTripDistanceEnabled = it)) },
            testTag = "rule_toggle_max_distance"
          )
          if (rules.maxTripDistanceEnabled) {
            val sliderDist = (rules.maxTripDistanceKm ?: 10.0).toFloat()
            SliderWithValue(
              label = "Distancia máxima",
              valueText = if (rules.maxTripDistanceKm == null) "Sin fijar" else "${String.format(Locale.US, "%.1f", rules.maxTripDistanceKm)} km",
              value = sliderDist,
              onValueChange = {
                val snapped = (it * 2f).roundToInt() / 2.0
                onSaveRules(rules.copy(maxTripDistanceKm = snapped))
              },
              valueRange = 2f..30f
            )
          }
        }
      }

      // 3. Zonas y bandas personales (closed by default)
      val zonesSummary = buildString {
        append(
          if (rules.avoidZoneEnabled && rules.avoidZones.isNotEmpty()) {
            "${rules.avoidZones.size} zona(s) evitada(s)"
          } else {
            "Sin zonas evitadas"
          }
        )
        append(" · ")
        append(if (rules.rejectionStreakEnabled) "Racha ON" else "Racha OFF")
        append(" · ")
        append(if (rules.fareBandsEnabled) "${rules.fareBands.size} banda(s)" else "Bandas OFF")
      }
      CollapsibleSettingsSection(
        title = "Zonas y bandas personales",
        summary = zonesSummary,
        expanded = zonesSectionExpanded,
        onToggleExpand = { zonesSectionExpanded = !zonesSectionExpanded },
        testTag = "settings_section_zones"
      ) {
        RuleToggleHeader(
          title = "Evitar zonas específicas",
          subtitle = if (rules.avoidZones.isEmpty()) {
            "Selecciona alcaldías de CDMX o municipios del Edo. de México"
          } else {
            "${rules.avoidZones.size} zona(s): ${rules.avoidZones.joinToString(", ")}"
          },
          checked = rules.avoidZoneEnabled,
          onCheckedChange = { onSaveRules(rules.copy(avoidZoneEnabled = it)) },
          testTag = "rule_toggle_avoid_zone"
        )
        if (rules.avoidZoneEnabled) {
          AvoidZoneChipSelector(
            selectedZones = rules.avoidZones,
            onToggleZone = { zone ->
              val updated = if (rules.avoidZones.contains(zone)) {
                rules.avoidZones - zone
              } else {
                rules.avoidZones + zone
              }
              onSaveRules(rules.copy(avoidZones = updated))
            }
          )
          Text("Aplicar regla cuando el viaje sea:", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = rules.avoidZoneMinKm == null,
              onClick = { onSaveRules(rules.copy(avoidZoneMinKm = null)) },
              label = { Text("Cualquier km") }
            )
            listOf(10.0, 15.0, 20.0).forEach { km ->
              FilterChip(
                selected = rules.avoidZoneMinKm == km,
                onClick = { onSaveRules(rules.copy(avoidZoneMinKm = km)) },
                label = { Text("> ${km.toInt()} km") }
              )
            }
          }
        }

        CollapsibleSubSection(
          title = "Racha de rechazos",
          summary = if (rules.rejectionStreakEnabled) {
            "Activa (${rules.maxConsecutiveRejections} seguidos · ≥$${rules.streakOverrideMinFareMxn.roundToInt()})"
          } else {
            "Apagada"
          },
          expanded = streakExpanded,
          onToggleExpand = { streakExpanded = !streakExpanded },
          testTag = "settings_subsection_streak"
        ) {
          RuleToggleHeader(
            title = "Activar regla de racha",
            subtitle = "Sugiere aceptar tras rechazos seguidos si alcanza tarifa",
            checked = rules.rejectionStreakEnabled,
            onCheckedChange = { onSaveRules(rules.copy(rejectionStreakEnabled = it)) },
            testTag = "rule_toggle_streak"
          )
          if (rules.rejectionStreakEnabled) {
            Text("Máximo de rechazos seguidos", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(1, 2, 3, 4).forEach { count ->
                FilterChip(
                  selected = rules.maxConsecutiveRejections == count,
                  onClick = { onSaveRules(rules.copy(maxConsecutiveRejections = count)) },
                  label = { Text("$count") }
                )
              }
            }
            SliderWithValue(
              label = "Aceptar en siguiente oferta desde",
              valueText = "$${rules.streakOverrideMinFareMxn.roundToInt()} MXN",
              value = rules.streakOverrideMinFareMxn.toFloat(),
              onValueChange = { onSaveRules(rules.copy(streakOverrideMinFareMxn = it.roundToInt().toDouble())) },
              valueRange = 20f..80f
            )
          }
        }

        CollapsibleSubSection(
          title = "Bandas de tarifa personalizadas",
          summary = if (rules.fareBandsEnabled) {
            "Activa (${rules.fareBands.size} banda(s))"
          } else {
            "Apagada"
          },
          expanded = fareBandsExpanded,
          onToggleExpand = { fareBandsExpanded = !fareBandsExpanded },
          testTag = "settings_subsection_bands"
        ) {
          RuleToggleHeader(
            title = "Activar bandas de tarifa",
            subtitle = "Rangos de tarifa con km y tiempo de recogida específicos",
            checked = rules.fareBandsEnabled,
            onCheckedChange = { onSaveRules(rules.copy(fareBandsEnabled = it)) },
            testTag = "rule_toggle_fare_bands"
          )
          if (rules.fareBandsEnabled) {
            rules.fareBands.forEach { band ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier = Modifier.padding(10.dp)
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Text(band.name, style = MaterialTheme.typography.titleSmall)
                      VerdictBadge(verdict = band.targetVerdict)
                    }
                    Text(
                      text = "$${band.minFareMxn.roundToInt()}-$${band.maxFareMxn.roundToInt()} MXN" +
                        (if (band.minKm != null || band.maxKm != null) " · ${band.minKm?.toInt() ?: 0}-${band.maxKm?.toInt() ?: "∞"} km" else "") +
                        (band.maxPickupMinutes?.let { " · recogida ≤${it}m" } ?: ""),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                  IconButton(onClick = {
                    onSaveRules(rules.copy(fareBands = rules.fareBands.filterNot { it.id == band.id }))
                  }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Eliminar banda")
                  }
                }
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { showAddBandDialog = true },
                modifier = Modifier.weight(1f)
              ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("Agregar banda")
              }
              if (rules.fareBands.isEmpty()) {
                TextButton(onClick = {
                  onSaveRules(rules.copy(fareBands = sampleExampleBands()))
                }) {
                  Text("Cargar ejemplos")
                }
              }
            }
          }
        }
      }

      // 4. Lectura de pantalla (closed by default)
      CollapsibleSettingsSection(
        title = "Lectura de pantalla",
        summary = profile.captureMethod.labelEs,
        expanded = captureSectionExpanded,
        onToggleExpand = { captureSectionExpanded = !captureSectionExpanded },
        testTag = "settings_section_capture"
      ) {
        val availableMethods = CaptureMethod.entries.filter {
          it != CaptureMethod.ACCESSIBILITY_FALLBACK || BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK
        }
        availableMethods.forEach { method ->
          Surface(
            onClick = { onSaveProfile(profile.copy(captureMethod = method)) },
            shape = RoundedCornerShape(12.dp),
            color = if (profile.captureMethod == method) {
              MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
              MaterialTheme.colorScheme.surfaceVariant
            },
            border = if (profile.captureMethod == method) {
              BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            } else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(method.labelEs, style = MaterialTheme.typography.titleMedium)
              Text(
                method.subtitleEs,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
        Text(
          text = "Todo el procesamiento ocurre en tu teléfono. Ninguna captura sale del dispositivo.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CollapsibleSubSection(
          title = "Configurar patrones regex (OCR)",
          summary = "Patrones de respaldo por si cambia la pantalla",
          expanded = regexExpanded,
          onToggleExpand = { regexExpanded = !regexExpanded },
          testTag = "settings_subsection_regex"
        ) {
          OutlinedTextField(
            value = regexConfig.farePattern,
            onValueChange = { onSaveRegex(regexConfig.copy(farePattern = it)) },
            label = { Text("Regex tarifa (MXN)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = regexConfig.tripKmPattern,
            onValueChange = { onSaveRegex(regexConfig.copy(tripKmPattern = it)) },
            label = { Text("Regex distancia (km)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = regexConfig.pickupMinutesPattern,
            onValueChange = { onSaveRegex(regexConfig.copy(pickupMinutesPattern = it)) },
            label = { Text("Regex minutos de recogida") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = regexConfig.destinationPattern,
            onValueChange = { onSaveRegex(regexConfig.copy(destinationPattern = it)) },
            label = { Text("Regex destino / zona") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          TextButton(onClick = { onSaveRegex(RegexConfig()) }) {
            Text("Restaurar regex por defecto")
          }
        }
      }

      // 5. App y suscripción (closed by default)
      CollapsibleSettingsSection(
        title = "App y suscripción",
        summary = "v${BuildConfig.VERSION_NAME} (cód. ${BuildConfig.VERSION_CODE})",
        expanded = appSectionExpanded,
        onToggleExpand = { appSectionExpanded = !appSectionExpanded },
        testTag = "settings_section_app"
      ) {
        AboutAndOtaSubsection(
          profile = profile,
          otaState = otaState,
          onSaveProfile = onSaveProfile,
          onCheckOtaUpdates = onCheckOtaUpdates,
          onStartOtaUpdate = onStartOtaUpdate
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Quitar anuncios (pago único)", style = MaterialTheme.typography.titleMedium)
            Text(
              text = if (profile.adsRemoved) {
                "Anuncios desactivados en esta app."
              } else {
                "${BillingPlaceholderManager.DISPLAY_PRICE_MXN} · Google Play Billing (placeholder)"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          if (!profile.adsRemoved) {
            Button(
              onClick = onPurchaseRemoveAds,
              modifier = Modifier.testTag("settings_remove_ads_button")
            ) {
              Text("Quitar")
            }
          }
        }

        OutlinedButton(
          onClick = { showReopenWizardConfirm = true },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_reopen_wizard_button")
        ) {
          Text("Volver a ejecutar asistente inicial")
        }

        CollapsibleSubSection(
          title = "Depuración",
          summary = "Texto OCR crudo, campos leídos y copiar registro",
          expanded = debugExpanded,
          onToggleExpand = { debugExpanded = !debugExpanded },
          testTag = "settings_subsection_debug"
        ) {
          DebugDiagnosticsSubsection(
            overlayState = overlayState,
            onOpenOcrSimulator = { showSimulateOcrDialog = true },
            onCopyLog = onCopyLog
          )
        }
      }
    }
  }

  if (showAddBandDialog) {
    AddFareBandDialog(
      onDismiss = { showAddBandDialog = false },
      onAdd = { band ->
        onSaveRules(rules.copy(fareBands = rules.fareBands + band))
        showAddBandDialog = false
      }
    )
  }

  if (showSimulateOcrDialog) {
    SimulateOcrDialog(
      onDismiss = { showSimulateOcrDialog = false },
      onSimulate = { raw ->
        onSimulateOcrText(raw)
        showSimulateOcrDialog = false
      }
    )
  }

  if (showReopenWizardConfirm) {
    AlertDialog(
      onDismissRequest = { showReopenWizardConfirm = false },
      title = { Text("¿Reiniciar asistente inicial?") },
      text = {
        Text("Tus datos y reglas actuales se mantendrán como punto de partida para revisarlos paso a paso.")
      },
      confirmButton = {
        Button(
          onClick = {
            showReopenWizardConfirm = false
            onReopenWizard()
          },
          modifier = Modifier.testTag("confirm_reopen_wizard_button")
        ) {
          Text("Sí, volver a ejecutar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showReopenWizardConfirm = false }) {
          Text("Cancelar")
        }
      }
    )
  }
}

private fun DriverProfile.copy(gasPricePerKmOrLiter: Double): DriverProfile =
  copy(gasPricePerLiterMxn = gasPricePerKmOrLiter)
