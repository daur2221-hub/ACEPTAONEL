package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.Verdict
import com.example.domain.model.ZoneCatalog
import com.example.ui.overlay.verdictColor
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun VerdictBadge(verdict: Verdict, modifier: Modifier = Modifier) {
  val color = verdictColor(verdict)
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.16f),
    border = BorderStroke(1.dp, color),
    modifier = modifier
  ) {
    Text(
      text = verdict.labelEs,
      color = color,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    )
  }
}

@Composable
fun SliderWithValue(
  label: String,
  valueText: String,
  value: Float,
  onValueChange: (Float) -> Unit,
  valueRange: ClosedFloatingPointRange<Float>,
  steps: Int = 0,
  enabled: Boolean = true,
  modifier: Modifier = Modifier
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth()
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f)
      )
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (enabled) 1f else 0.4f)
      ) {
        Text(
          text = valueText,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
      }
    }
    Slider(
      value = value.coerceIn(valueRange.start, valueRange.endInclusive),
      onValueChange = onValueChange,
      valueRange = valueRange,
      steps = steps,
      enabled = enabled,
      colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.outline
      )
    )
  }
}

@Composable
fun RuleToggleHeader(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleMedium)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvoidZoneChipSelector(
  selectedZones: List<String>,
  onToggleZone: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier.fillMaxWidth()
  ) {
    Text(
      text = "Ciudad de México (CDMX)",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      val allSelected = selectedZones.contains(ZoneCatalog.ALL_CDMX)
      FilterChip(
        selected = allSelected,
        onClick = { onToggleZone(ZoneCatalog.ALL_CDMX) },
        label = { Text(ZoneCatalog.ALL_CDMX) },
        modifier = Modifier.testTag("zone_chip_all_cdmx")
      )
      ZoneCatalog.CDMX_ALCALDIAS.forEach { alcaldia ->
        FilterChip(
          selected = selectedZones.contains(alcaldia),
          onClick = { onToggleZone(alcaldia) },
          label = { Text(alcaldia) }
        )
      }
    }

    Text(
      text = "Estado de México (municipios cercanos)",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      ZoneCatalog.EDOMEX_MUNICIPALITIES.forEach { municipio ->
        FilterChip(
          selected = selectedZones.contains(municipio),
          onClick = { onToggleZone(municipio) },
          label = { Text(municipio) }
        )
      }
    }
  }
}

@Composable
fun DriverDisclaimerCard(
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(14.dp)
    ) {
      Text(
        text = "PARA QUIÉN ES ACEPTA O NEL",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = "Acepta o Nel es solo para conductores de DiDi que llevan pasajeros en auto o moto (DiDi Express, DiDi Moto, DiDi Taxi).",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
      Text(
        text = "No es para:",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(
          "• Repartir comida de DiDi Food / DiDi Repartidor",
          "• DiDi Entrega (paquetes o documentos)",
          "• Pasajeros",
          "• Uber (por ahora)"
        ).forEach { bullet ->
          Text(
            text = bullet,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
      Text(
        text = "No somos DiDi ni Uber. Solo te decimos si ese viaje te conviene o nel. La decisión siempre es tuya.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
    }
  }
}

@Composable
fun MinPerKmSuggestionBanner(
  costPerKmMxn: Double,
  netPerHourMxn: Double,
  measuredSpeedKmh: Double,
  totalTrips: Int,
  currentMinPerKmMxn: Double,
  suggestedMinPerKmMxn: Double,
  onAcceptSuggested: () -> Unit,
  onKeepCurrent: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(12.dp)
    ) {
      Text(
        text = "Sugerencia de mínimo por km: $${suggestedMinPerKmMxn.roundToInt()} MXN/km",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
      )
      Text(
        text = "Cálculo con tus datos: $${String.format(Locale.US, "%.2f", costPerKmMxn)}/km de gasolina + $${netPerHourMxn.roundToInt()}/h meta ÷ ${String.format(Locale.US, "%.1f", measuredSpeedKmh)} km/h (tu velocidad promedio medida en $totalTrips viajes reales), redondeado hacia arriba al siguiente peso.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        OutlinedButton(
          onClick = onKeepCurrent,
          modifier = Modifier.weight(1f)
        ) {
          Text("Mantener $${String.format(Locale.US, "%.1f", currentMinPerKmMxn)}/km")
        }
        Button(
          onClick = onAcceptSuggested,
          modifier = Modifier.weight(1f)
        ) {
          Text("Usar $${suggestedMinPerKmMxn.roundToInt()}/km")
        }
      }
    }
  }
}

fun formatMxn(value: Double): String {
  return String.format(Locale.US, "$%,.2f", value)
}
