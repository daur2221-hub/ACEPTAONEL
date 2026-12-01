package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DriverProfile
import com.example.domain.model.PickupLimitMode
import com.example.domain.model.RealSpeedStats
import com.example.domain.model.RuleConfig
import com.example.domain.model.SpeedAndRuleCalculator
import com.example.ui.components.AvoidZoneChipSelector
import com.example.ui.components.DriverDisclaimerCard
import com.example.ui.components.MinPerKmSuggestionBanner
import com.example.ui.components.RuleToggleHeader
import com.example.ui.components.SliderWithValue
import com.example.ui.theme.VerdictAceptaColor
import com.example.ui.theme.VerdictMasOMenosColor
import com.example.ui.theme.VerdictNelColor
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWizardScreen(
  initialProfile: DriverProfile,
  initialRules: RuleConfig,
  realSpeedStats: RealSpeedStats,
  permissions: SystemPermissionsState,
  onRequestNotifications: () -> Unit,
  onRequestOverlay: () -> Unit,
  onRequestBattery: () -> Unit,
  onComplete: (DriverProfile, RuleConfig) -> Unit
) {
  var step by remember { mutableIntStateOf(0) }
  var showSummary by remember { mutableStateOf(false) }
  var editingFromSummary by remember { mutableStateOf(false) }
  val totalSteps = 6

  var driverName by remember { mutableStateOf(initialProfile.driverName) }
  var motoModel by remember { mutableStateOf(initialProfile.motorcycleMakeModel) }

  var kmPerLiter by remember { mutableFloatStateOf(initialProfile.kmPerLiter.toFloat()) }
  var gasPrice by remember { mutableFloatStateOf(initialProfile.gasPricePerLiterMxn.toFloat()) }

  var dailyNetGoal by remember { mutableFloatStateOf(initialProfile.dailyNetGoalMxn.toFloat()) }
  var workHours by remember { mutableIntStateOf(initialProfile.dailyWorkHours.coerceIn(2, 14)) }

  var minFare by remember { mutableFloatStateOf(initialRules.minFareMxn.toFloat().coerceIn(10f, 60f)) }
  var minFareEnabled by remember { mutableStateOf(initialRules.minFareEnabled) }
  var maxPickupEnabled by remember { mutableStateOf(initialRules.maxPickupEnabled) }
  var maxPickupMode by remember { mutableStateOf(initialRules.maxPickupMode) }
  var maxPickupKm by remember { mutableStateOf(initialRules.maxPickupKm) }
  var maxPickupMinutes by remember { mutableIntStateOf(initialRules.maxPickupMinutes) }

  var avoidZoneEnabled by remember { mutableStateOf(initialRules.avoidZoneEnabled) }
  var avoidZones by remember { mutableStateOf(initialRules.avoidZones) }
  var avoidZoneMinKm by remember { mutableStateOf(initialRules.avoidZoneMinKm) }

  // Wizard rules start from existing Settings (or 6.0 default), never silently overwritten from hourly goal
  var minHourlyEnabled by remember { mutableStateOf(initialRules.minHourlyEnabled) }
  var minPerKmEnabled by remember { mutableStateOf(initialRules.minPerKmEnabled) }
  var minPerKmMxn by remember { mutableFloatStateOf(initialRules.minPerKmMxn.toFloat()) }
  var suggestionDismissed by remember { mutableStateOf(false) }

  val estimatedCostPerKm = if (kmPerLiter > 0f) (gasPrice / kmPerLiter).toDouble() else 0.7
  // Always derived directly from daily net goal ÷ hours (never a $150 default)
  val wizardHourlyNet = (dailyNetGoal / workHours.coerceAtLeast(1)).roundToInt().coerceAtLeast(20)
  val suggestedMinPerKm = SpeedAndRuleCalculator.suggestMinPerKm(
    costPerKmMxn = estimatedCostPerKm,
    netPerHourMxn = wizardHourlyNet.toDouble(),
    measuredSpeedKmh = realSpeedStats.measuredSpeedKmh
  )

  BackHandler(enabled = showSummary || step > 0) {
    if (showSummary) {
      showSummary = false
      step = totalSteps - 1
    } else {
      step -= 1
    }
  }

  Scaffold { innerPadding ->
    Box(
      contentAlignment = Alignment.TopCenter,
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 600.dp)
          .fillMaxSize()
          .padding(horizontal = 20.dp, vertical = 16.dp)
      ) {
        Text(
          text = if (showSummary) {
            "Resumen final"
          } else {
            "Configuración inicial · Paso ${step + 1} de $totalSteps"
          },
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = {
            if (showSummary) 1f else (step + 1).toFloat() / totalSteps.toFloat()
          },
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.outline,
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))

        Column(
          verticalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
        ) {
          if (showSummary) {
            // One-screen summary of everything the driver chose, with Edit button per item
            Text(
              text = "Todo listo, ${driverName.ifBlank { "Repartidor" }}",
              style = MaterialTheme.typography.headlineMedium
            )
            Text(
              text = "Revisa tu configuración en palabras simples. Si quieres cambiar algo, toca Editar.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SummaryItemRow(
              title = "Repartidor y moto",
              description = "${driverName.ifBlank { "Repartidor" }} en ${motoModel.ifBlank { "Motocicleta" }}",
              onEdit = {
                editingFromSummary = true
                showSummary = false
                step = 0
              }
            )
            SummaryItemRow(
              title = "Gasto de gasolina",
              description = "${kmPerLiter.roundToInt()} km/l a $${String.format(Locale.US, "%.1f", gasPrice)}/L = $${String.format(Locale.US, "%.2f", estimatedCostPerKm)} MXN por cada km",
              onEdit = {
                editingFromSummary = true
                showSummary = false
                step = 1
              }
            )
            SummaryItemRow(
              title = "Meta diaria y ritmo",
              description = "Ganar $${((dailyNetGoal / 50f).roundToInt() * 50)} MXN libres en $workHours horas ($wizardHourlyNet MXN/hora netos)",
              onEdit = {
                editingFromSummary = true
                showSummary = false
                step = 2
              }
            )
            SummaryItemRow(
              title = "Tarifa mínima y recogida",
              description = buildString {
                if (minFareEnabled) {
                  append("Mínimo $${minFare.roundToInt()} MXN por viaje")
                } else {
                  append("Sin tarifa mínima por viaje")
                }
                append(" · Recogida: ")
                if (!maxPickupEnabled) {
                  append("Sin límite")
                } else if (maxPickupMode == PickupLimitMode.KM) {
                  append("máx ${maxPickupKm.toInt()} km")
                } else {
                  append("máx $maxPickupMinutes min")
                }
              },
              onEdit = {
                editingFromSummary = true
                showSummary = false
                step = 3
              }
            )
            SummaryItemRow(
              title = "Alertas y zonas evitadas",
              description = buildString {
                val active = buildList {
                  if (minHourlyEnabled) add("$wizardHourlyNet/h netos")
                  if (minPerKmEnabled) add("$${String.format(Locale.US, "%.1f", minPerKmMxn)}/km")
                  if (minFareEnabled) add("mín $${minFare.roundToInt()}") else add("tarifa: Sin mínimo")
                  if (maxPickupEnabled) {
                    add(if (maxPickupMode == PickupLimitMode.KM) "recogida ≤${maxPickupKm.toInt()} km" else "recogida ≤$maxPickupMinutes min")
                  }
                }
                append(if (active.isEmpty()) "Sin alertas activas" else "Activas: ${active.joinToString(" · ")}")
                append("\nZonas a evitar: ")
                append(
                  if (avoidZoneEnabled && avoidZones.isNotEmpty()) avoidZones.joinToString(", ")
                  else "Ninguna"
                )
              },
              onEdit = {
                editingFromSummary = true
                showSummary = false
                step = 4
              }
            )
            val grantedCount = listOf(
              permissions.notificationsGranted,
              permissions.overlayGranted,
              permissions.batteryOptimizationIgnored
            ).count { it }
            SummaryItemRow(
              title = "Permisos del teléfono",
              description = "$grantedCount de 3 permisos listos",
              onEdit = {
                editingFromSummary = true
                showSummary = false
                step = 5
              }
            )
          } else {
            when (step) {
              0 -> {
                Image(
                  painter = painterResource(id = R.drawable.img_moto_rider_hero),
                  contentDescription = "Ilustración de repartidor en motocicleta",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
                    .clip(RoundedCornerShape(18.dp))
                )
                Text(
                  text = "¡Bienvenido a Acepta o Nel!",
                  style = MaterialTheme.typography.headlineMedium
                )
                Text(
                  text = "Tu copiloto para saber en segundos qué viaje te conviene. Cuéntanos cómo te llamas y qué vehículo usas.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DriverDisclaimerCard(modifier = Modifier.testTag("onboarding_disclaimer_card"))
                OutlinedTextField(
                  value = driverName,
                  onValueChange = { driverName = it },
                  label = { Text("¿Cómo te llamas?") },
                  placeholder = { Text("Ej. Carlos, Lupita...") },
                  singleLine = true,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_name_input")
                )
                OutlinedTextField(
                  value = motoModel,
                  onValueChange = { motoModel = it },
                  label = { Text("¿Qué motocicleta manejas (marca y modelo)?") },
                  placeholder = { Text("Ej. Italika FT150, Honda Cargo...") },
                  singleLine = true,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_moto_input")
                )
                Text("Modelos populares en México:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  listOf("Italika FT150", "Honda Cargo 150", "Vento Workman 150", "Yamaha YBR 125").forEach { model ->
                    FilterChip(
                      selected = motoModel.equals(model, ignoreCase = true),
                      onClick = { motoModel = model },
                      label = { Text(model) }
                    )
                  }
                }
              }

              1 -> {
                Text(
                  text = "Gasolina de tu moto",
                  style = MaterialTheme.typography.headlineMedium
                )
                Text(
                  text = "Con estos dos datos calculamos cuánto te cuesta recorrer cada kilómetro.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SliderWithValue(
                  label = "¿Cuántos km/l rinde tu moto?",
                  valueText = "${kmPerLiter.roundToInt()} km/l",
                  value = kmPerLiter,
                  onValueChange = { kmPerLiter = it },
                  valueRange = 15f..60f
                )
                SliderWithValue(
                  label = "¿Cuánto cuesta el litro de gasolina?",
                  valueText = "$${String.format(Locale.US, "%.1f", gasPrice)} MXN/L",
                  value = gasPrice,
                  onValueChange = { gasPrice = it },
                  valueRange = 18f..30f
                )
                EstimateCard(
                  title = "Tu gasto estimado por kilómetro",
                  value = "$${String.format(Locale.US, "%.2f", estimatedCostPerKm)} MXN/km",
                  subtitle = "Cada viaje descontará la distancia de recogida y entrega con este costo."
                )
              }

              2 -> {
                Text(
                  text = "Tu meta del día",
                  style = MaterialTheme.typography.headlineMedium
                )
                Text(
                  text = "Elige cuánto dinero libre te quieres llevar al terminar tu turno y cuántas horas vas a trabajar.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SliderWithValue(
                  label = "¿Cuánto neto quieres ganar al día?",
                  valueText = "$${(dailyNetGoal / 50f).roundToInt() * 50} MXN",
                  value = dailyNetGoal,
                  onValueChange = { dailyNetGoal = ((it / 50f).roundToInt() * 50).toFloat() },
                  valueRange = 200f..2000f
                )
                SliderWithValue(
                  label = "¿Cuántas horas vas a trabajar?",
                  valueText = "$workHours h",
                  value = workHours.toFloat(),
                  onValueChange = { workHours = it.roundToInt().coerceIn(2, 14) },
                  valueRange = 2f..14f
                )
                EstimateCard(
                  title = "Ritmo necesario por hora",
                  value = "$$wizardHourlyNet MXN/hora netos",
                  subtitle = "Es lo que necesitas ganar libre cada hora para lograr tu meta diaria."
                )
              }

              3 -> {
                Text(
                  text = "Tarifa mínima y recogida",
                  style = MaterialTheme.typography.headlineMedium
                )
                Text(
                  text = "Define lo mínimo que debe pagar un viaje y qué tan lejos estás dispuesto a ir por él.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val fareSliderPosition = if (minFareEnabled) minFare.coerceIn(10f, 60f) else 9f
                SliderWithValue(
                  label = "¿Cuál es la tarifa mínima que aceptarías?",
                  valueText = if (minFareEnabled) "$${minFare.roundToInt()} MXN" else "Sin mínimo",
                  value = fareSliderPosition,
                  onValueChange = { raw ->
                    val snapped = raw.roundToInt()
                    if (snapped <= 9) {
                      minFareEnabled = false
                    } else {
                      minFareEnabled = true
                      minFare = snapped.toFloat()
                    }
                  },
                  valueRange = 9f..60f,
                  steps = 50,
                  modifier = Modifier.testTag("wizard_min_fare_slider")
                )
                Text(
                  text = "Desliza todo a la izquierda para elegir Sin mínimo (deciden las demás reglas).",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = "¿Qué tan lejos irías por una recogida?",
                  style = MaterialTheme.typography.titleMedium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  FilterChip(
                    selected = !maxPickupEnabled,
                    onClick = { maxPickupEnabled = false },
                    label = { Text("Sin límite") },
                    modifier = Modifier.testTag("wizard_pickup_no_limit")
                  )
                  listOf(2.0, 3.0, 4.0, 5.0).forEach { km ->
                    FilterChip(
                      selected = maxPickupEnabled && maxPickupMode == PickupLimitMode.KM && maxPickupKm == km,
                      onClick = {
                        maxPickupEnabled = true
                        maxPickupMode = PickupLimitMode.KM
                        maxPickupKm = km
                      },
                      label = { Text("${km.toInt()} km") }
                    )
                  }
                  listOf(5, 7, 10).forEach { min ->
                    FilterChip(
                      selected = maxPickupEnabled && maxPickupMode == PickupLimitMode.MINUTES && maxPickupMinutes == min,
                      onClick = {
                        maxPickupEnabled = true
                        maxPickupMode = PickupLimitMode.MINUTES
                        maxPickupMinutes = min
                      },
                      label = { Text("$min min") }
                    )
                  }
                }
              }

              4 -> {
                // Step 5 of 6: Confirmation screen "Así te voy a avisar"
                Text(
                  text = "Así te voy a avisar",
                  style = MaterialTheme.typography.headlineMedium
                )
                Text(
                  text = "Con tus datos ya dejé activas estas alertas. Puedes apagar cualquiera si prefieres.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Plain-language verdict bands derived from the driver's own numbers
                Card(
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                  ) {
                    VerdictExplanationRow(
                      color = VerdictAceptaColor,
                      label = "ACEPTA (Verde)",
                      text = buildString {
                        append("Viajes que pasan tus reglas de ganancia ($wizardHourlyNet MXN/h netos y $${String.format(Locale.US, "%.1f", minPerKmMxn)}/km)")
                        if (minFareEnabled) {
                          append(" y tu tarifa mínima de $${minFare.roundToInt()} MXN.")
                        } else {
                          append(" (sin filtro por tarifa mínima).")
                        }
                      }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    VerdictExplanationRow(
                      color = VerdictMasOMenosColor,
                      label = "MÁS O MENOS (Ámbar)",
                      text = "Viajes que pasan justo al límite (entre $${String.format(Locale.US, "%.1f", minPerKmMxn)} y $${String.format(Locale.US, "%.1f", minPerKmMxn + 0.5)}/km) o en banda ámbar."
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    VerdictExplanationRow(
                      color = VerdictNelColor,
                      label = "NEL (Rojo)",
                      text = "Viajes en zona de riesgo, debajo de tu tarifa o ganancia mínima, o hacia una zona que prefieres evitar."
                    )
                  }
                }

                if (suggestedMinPerKm != null &&
                  realSpeedStats.measuredSpeedKmh != null &&
                  !suggestionDismissed &&
                  kotlin.math.abs(suggestedMinPerKm - minPerKmMxn.toDouble()) >= 0.1
                ) {
                  MinPerKmSuggestionBanner(
                    costPerKmMxn = estimatedCostPerKm,
                    netPerHourMxn = wizardHourlyNet.toDouble(),
                    measuredSpeedKmh = realSpeedStats.measuredSpeedKmh,
                    totalTrips = realSpeedStats.totalTrips,
                    currentMinPerKmMxn = minPerKmMxn.toDouble(),
                    suggestedMinPerKmMxn = suggestedMinPerKm,
                    onAcceptSuggested = {
                      minPerKmMxn = suggestedMinPerKm.toFloat()
                      minPerKmEnabled = true
                      suggestionDismissed = true
                    },
                    onKeepCurrent = { suggestionDismissed = true }
                  )
                }

                // Pre-enabled wizard rules (no $150 default, no hidden preset trip time, pickup matches Step 4)
                RuleToggleHeader(
                  title = "Ritmo mínimo ($wizardHourlyNet MXN/h netos)",
                  subtitle = "Se calcula solo cuando DiDi muestra la duración del viaje.",
                  checked = minHourlyEnabled,
                  onCheckedChange = { minHourlyEnabled = it },
                  testTag = "wizard_toggle_hourly"
                )
                RuleToggleHeader(
                  title = "Mínimo por km ($${String.format(Locale.US, "%.1f", minPerKmMxn)} MXN/km)",
                  subtitle = if (realSpeedStats.measuredSpeedKmh == null) {
                    "Valor inicial recomendado ($${String.format(Locale.US, "%.1f", minPerKmMxn)}/km, no calculado). Se ajustará cuando tengas viajes reales."
                  } else {
                    "Asegura que el pago cubra gasolina y desgaste por cada km de viaje."
                  },
                  checked = minPerKmEnabled,
                  onCheckedChange = { minPerKmEnabled = it },
                  testTag = "wizard_toggle_km"
                )
                RuleToggleHeader(
                  title = if (minFareEnabled) {
                    "Tarifa mínima ($${minFare.roundToInt()} MXN)"
                  } else {
                    "Tarifa mínima (Sin mínimo)"
                  },
                  subtitle = if (minFareEnabled) {
                    "Descarta viajes por debajo de $${minFare.roundToInt()} MXN."
                  } else {
                    "Elegiste Sin mínimo: las demás reglas deciden el veredicto."
                  },
                  checked = minFareEnabled,
                  onCheckedChange = { minFareEnabled = it },
                  testTag = "wizard_toggle_fare"
                )
                if (maxPickupEnabled) {
                  val limitText = if (maxPickupMode == PickupLimitMode.KM) {
                    "máximo ${maxPickupKm.toInt()} km"
                  } else {
                    "máximo $maxPickupMinutes min"
                  }
                  RuleToggleHeader(
                    title = "Límite de recogida ($limitText)",
                    subtitle = "Según lo que elegiste en el paso anterior.",
                    checked = maxPickupEnabled,
                    onCheckedChange = { maxPickupEnabled = it },
                    testTag = "wizard_toggle_pickup"
                  )
                } else {
                  RuleToggleHeader(
                    title = "Límite de recogida",
                    subtitle = "Elegiste Sin límite (desactivada).",
                    checked = false,
                    onCheckedChange = { maxPickupEnabled = it },
                    testTag = "wizard_toggle_pickup"
                  )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Avoid-zone chips (never free text)
                RuleToggleHeader(
                  title = "¿Quieres evitar alguna zona?",
                  subtitle = if (avoidZones.isEmpty()) {
                    "Opcional: elige alcaldías de CDMX o municipios del Edo. de México."
                  } else {
                    "Evitando: ${avoidZones.joinToString(", ")}"
                  },
                  checked = avoidZoneEnabled,
                  onCheckedChange = { avoidZoneEnabled = it },
                  testTag = "wizard_toggle_avoid_zone"
                )
                if (avoidZoneEnabled) {
                  AvoidZoneChipSelector(
                    selectedZones = avoidZones,
                    onToggleZone = { zone ->
                      avoidZones = if (avoidZones.contains(zone)) {
                        avoidZones - zone
                      } else {
                        avoidZones + zone
                      }
                    }
                  )
                  Text("¿Cuándo evitar esas zonas?", style = MaterialTheme.typography.labelLarge)
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                      selected = avoidZoneMinKm == null,
                      onClick = { avoidZoneMinKm = null },
                      label = { Text("Cualquier distancia") }
                    )
                    listOf(10.0, 15.0, 20.0).forEach { km ->
                      FilterChip(
                        selected = avoidZoneMinKm == km,
                        onClick = { avoidZoneMinKm = km },
                        label = { Text("Solo > ${km.toInt()} km") }
                      )
                    }
                  }
                }
              }

              5 -> {
                // Step 6 of 6: Required System Permissions (skippable, refreshes on return)
                Text(
                  text = "Permisos para funcionar",
                  style = MaterialTheme.typography.headlineMedium
                )
                Text(
                  text = "Activa estos 3 permisos para que el marco de aviso y el lector funcionen sobre DiDi. Puedes omitirlo y activarlos después.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                WizardPermissionCard(
                  title = "Notificaciones",
                  explanation = "Necesaria para mostrar la notificación fija mientras tu turno está activo.",
                  granted = permissions.notificationsGranted,
                  icon = Icons.Filled.NotificationsActive,
                  onGrantClick = onRequestNotifications,
                  testTag = "wizard_perm_notifications"
                )
                WizardPermissionCard(
                  title = "Mostrar sobre otras apps",
                  explanation = "Necesaria para mostrar la burbuja flotante y el marco de veredicto sobre DiDi.",
                  granted = permissions.overlayGranted,
                  icon = Icons.Filled.Layers,
                  onGrantClick = onRequestOverlay,
                  testTag = "wizard_perm_overlay"
                )
                WizardPermissionCard(
                  title = "Batería sin optimización",
                  explanation = "Evita que Android pause el lector de pantalla a mitad de tu turno.",
                  granted = permissions.batteryOptimizationIgnored,
                  icon = Icons.Filled.BatteryChargingFull,
                  onGrantClick = onRequestBattery,
                  testTag = "wizard_perm_battery"
                )
              }
            }
          }
        }

        Spacer(Modifier.height(12.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          if (showSummary) {
            OutlinedButton(
              onClick = {
                showSummary = false
                step = totalSteps - 1
              },
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
              Spacer(Modifier.width(4.dp))
              Text("Atrás")
            }
            Button(
              onClick = {
                val finalProfile = initialProfile.copy(
                  driverName = driverName.trim().ifBlank { "Repartidor" },
                  motorcycleMakeModel = motoModel.trim().ifBlank { "Motocicleta" },
                  kmPerLiter = kmPerLiter.toDouble(),
                  gasPricePerLiterMxn = gasPrice.toDouble(),
                  dailyNetGoalMxn = ((dailyNetGoal / 50f).roundToInt() * 50).toDouble(),
                  dailyWorkHours = workHours,
                  onboardingCompleted = true
                )
                val finalRules = initialRules.copy(
                  minHourlyEnabled = minHourlyEnabled,
                  minHourlyMxn = wizardHourlyNet.toDouble(),
                  minPerKmEnabled = minPerKmEnabled,
                  minPerKmMxn = (minPerKmMxn * 2.0).roundToInt() / 2.0,
                  maxPickupEnabled = maxPickupEnabled,
                  maxPickupMode = maxPickupMode,
                  maxPickupKm = maxPickupKm,
                  maxPickupMinutes = maxPickupMinutes,
                  maxTripTimeEnabled = false,
                  minFareEnabled = minFareEnabled,
                  minFareMxn = minFare.roundToInt().toDouble(),
                  avoidZoneEnabled = avoidZoneEnabled && avoidZones.isNotEmpty(),
                  avoidZones = avoidZones,
                  avoidZoneMinKm = avoidZoneMinKm,
                  costPerKmMxn = finalProfile.estimatedCostPerKm
                )
                onComplete(finalProfile, finalRules)
              },
              modifier = Modifier
                .weight(1f)
                .testTag("onboarding_save_button")
            ) {
              Icon(Icons.Filled.Check, contentDescription = null)
              Spacer(Modifier.width(4.dp))
              Text("Guardar y comenzar")
            }
          } else {
            if (step > 0 && !editingFromSummary) {
              OutlinedButton(
                onClick = { step -= 1 },
                modifier = Modifier.weight(1f)
              ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Atrás")
              }
            }
            if (editingFromSummary) {
              Button(
                onClick = {
                  editingFromSummary = false
                  showSummary = true
                },
                modifier = Modifier
                  .weight(1f)
                  .testTag("onboarding_back_to_summary")
              ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Volver al resumen")
              }
            } else if (step < totalSteps - 1) {
              Button(
                onClick = { step += 1 },
                modifier = Modifier
                  .weight(1f)
                  .testTag("onboarding_next_button")
              ) {
                Text("Siguiente")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
              }
            } else {
              OutlinedButton(
                onClick = { showSummary = true },
                modifier = Modifier
                  .weight(1f)
                  .testTag("onboarding_skip_permissions")
              ) {
                Text("Saltar por ahora")
              }
              Button(
                onClick = { showSummary = true },
                modifier = Modifier
                  .weight(1f)
                  .testTag("onboarding_next_button")
              ) {
                Text("Ver resumen")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VerdictExplanationRow(
  color: Color,
  label: String,
  text: String
) {
  Row(
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Box(
      modifier = Modifier
        .padding(top = 5.dp)
        .size(10.dp)
        .clip(CircleShape)
        .background(color)
    )
    Column {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun WizardPermissionCard(
  title: String,
  explanation: String,
  granted: Boolean,
  icon: ImageVector,
  onGrantClick: () -> Unit,
  testTag: String
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    ),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(14.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
          )
          Text(text = title, style = MaterialTheme.typography.titleMedium)
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (granted) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
          } else {
            MaterialTheme.colorScheme.surfaceVariant
          }
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          ) {
            if (granted) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
              )
            }
            Text(
              text = if (granted) "Concedido" else "Pendiente",
              style = MaterialTheme.typography.labelSmall,
              color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
      Text(
        text = explanation,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      if (!granted) {
        Button(
          onClick = onGrantClick,
          modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
        ) {
          Text("Conceder permiso")
        }
      }
    }
  }
}

@Composable
private fun SummaryItemRow(
  title: String,
  description: String,
  onEdit: () -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.padding(14.dp)
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      TextButton(onClick = onEdit) {
        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Editar")
      }
    }
  }
}

@Composable
private fun EstimateCard(title: String, value: String, subtitle: String) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(text = title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.height(4.dp))
      Text(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}
