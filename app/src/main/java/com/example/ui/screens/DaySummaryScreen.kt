package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DaySummaryEntity
import com.example.ui.components.SliderWithValue
import com.example.ui.components.formatMxn
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DaySummaryScreen(
  days: List<DaySummaryEntity>,
  onUpdateDay: (DaySummaryEntity) -> Unit
) {
  var editingDay by remember { mutableStateOf<DaySummaryEntity?>(null) }

  if (days.isEmpty()) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp)
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
          imageVector = Icons.Outlined.CalendarToday,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("Aún no hay días registrados", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
          "Inicia tu turno o evalúa una oferta en la pestaña Hoy para comenzar tu bitácora diaria.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.fillMaxSize()
  ) {
    items(days, key = { it.dateIso }) { day ->
      DaySummaryCard(
        day = day,
        onEditClick = { editingDay = day },
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
      )
    }
  }

  editingDay?.let { target ->
    EditDaySummaryDialog(
      day = target,
      onDismiss = { editingDay = null },
      onSave = { updated ->
        onUpdateDay(updated)
        editingDay = null
      }
    )
  }
}

@Composable
private fun DaySummaryCard(
  day: DaySummaryEntity,
  onEditClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val durationText = "${day.durationMinutes / 60}h ${day.durationMinutes % 60}m"
  val hourlyText = "${formatMxn(day.hourlyNetMxn)}/h vs ${formatMxn(day.goalHourlyNetMxn)}/h"

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column {
          Text(
            text = day.dateIso,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "Neto: ${formatMxn(day.netMxn)} · Meta: ${formatMxn(day.dailyNetGoalMxn)}",
            style = MaterialTheme.typography.labelLarge,
            color = if (day.netMxn >= day.dailyNetGoalMxn) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            }
          )
        }
        IconButton(onClick = onEditClick) {
          Icon(Icons.Outlined.Edit, contentDescription = "Ajustar cierre del día")
        }
      }

      Spacer(Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(Modifier.height(10.dp))

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatCell("Bruto", formatMxn(day.grossMxn), Modifier.weight(1f))
        StatCell("Efectivo", formatMxn(day.cashMxn), Modifier.weight(1f))
        StatCell("Tarjeta", formatMxn(day.cardMxn), Modifier.weight(1f))
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatCell("Impuestos", formatMxn(day.taxesMxn), Modifier.weight(1f))
        StatCell("Viajes", "${day.tripsCount}", Modifier.weight(1f))
        StatCell("Duración", durationText, Modifier.weight(1f))
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatCell("Km reales", "${String.format(Locale.US, "%.1f", day.realKm)} km", Modifier.weight(1f))
        StatCell("Km/l real", String.format(Locale.US, "%.1f", day.realKmPerLiter), Modifier.weight(1f))
        StatCell("Costo/km", "$${String.format(Locale.US, "%.2f", day.effectiveCostPerKmMxn)}", Modifier.weight(1f))
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatCell("Gasolina día", formatMxn(day.gasSpentMxn), Modifier.weight(1f))
        StatCell("Neto", formatMxn(day.netMxn), Modifier.weight(1f))
        StatCell("$/h vs meta", hourlyText, Modifier.weight(1.4f))
      }
    }
  }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
private fun EditDaySummaryDialog(
  day: DaySummaryEntity,
  onDismiss: () -> Unit,
  onSave: (DaySummaryEntity) -> Unit
) {
  var cash by remember { mutableFloatStateOf(day.cashMxn.toFloat().coerceIn(0f, 3000f)) }
  var card by remember { mutableFloatStateOf(day.cardMxn.toFloat().coerceIn(0f, 3000f)) }
  var taxes by remember { mutableFloatStateOf(day.taxesMxn.toFloat().coerceIn(0f, 800f)) }
  var realKm by remember { mutableFloatStateOf(day.realKm.toFloat().coerceIn(0f, 350f)) }
  var gasSpent by remember { mutableFloatStateOf(day.gasSpentMxn.toFloat().coerceIn(0f, 1000f)) }
  var gasLiters by remember { mutableFloatStateOf(day.gasLitersUsed.toFloat().coerceIn(0f, 40f)) }
  var durationMin by remember { mutableFloatStateOf(day.durationMinutes.toFloat().coerceIn(0f, 900f)) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Ajustar día ${day.dateIso}") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.verticalScroll(rememberScrollState())
      ) {
        SliderWithValue(
          label = "Efectivo",
          valueText = "$${cash.roundToInt()} MXN",
          value = cash,
          onValueChange = { cash = it },
          valueRange = 0f..3000f
        )
        SliderWithValue(
          label = "Tarjeta",
          valueText = "$${card.roundToInt()} MXN",
          value = card,
          onValueChange = { card = it },
          valueRange = 0f..3000f
        )
        SliderWithValue(
          label = "Impuestos / retenciones",
          valueText = "$${taxes.roundToInt()} MXN",
          value = taxes,
          onValueChange = { taxes = it },
          valueRange = 0f..800f
        )
        SliderWithValue(
          label = "Km reales (odómetro)",
          valueText = "${realKm.roundToInt()} km",
          value = realKm,
          onValueChange = { realKm = it },
          valueRange = 0f..350f
        )
        SliderWithValue(
          label = "Gasolina del día",
          valueText = "$${gasSpent.roundToInt()} MXN",
          value = gasSpent,
          onValueChange = { gasSpent = it },
          valueRange = 0f..1000f
        )
        SliderWithValue(
          label = "Litros cargados",
          valueText = "${String.format(Locale.US, "%.1f", gasLiters)} L",
          value = gasLiters,
          onValueChange = { gasLiters = it },
          valueRange = 0f..40f
        )
        SliderWithValue(
          label = "Duración del turno",
          valueText = "${durationMin.roundToInt() / 60}h ${durationMin.roundToInt() % 60}m",
          value = durationMin,
          onValueChange = { durationMin = it },
          valueRange = 0f..900f
        )
      }
    },
    confirmButton = {
      Button(onClick = {
        val cashD = cash.roundToInt().toDouble()
        val cardD = card.roundToInt().toDouble()
        onSave(
          day.copy(
            cashMxn = cashD,
            cardMxn = cardD,
            grossMxn = maxOf(day.grossMxn, cashD + cardD),
            taxesMxn = taxes.roundToInt().toDouble(),
            realKm = realKm.roundToInt().toDouble(),
            gasSpentMxn = gasSpent.roundToInt().toDouble(),
            gasLitersUsed = (gasLiters * 10.0).roundToInt() / 10.0,
            durationMinutes = durationMin.roundToInt()
          )
        )
      }) {
        Text("Guardar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancelar")
      }
    }
  )
}
