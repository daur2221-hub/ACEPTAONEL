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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OfferEntity
import com.example.domain.model.DriverDecision
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import com.example.ui.components.VerdictBadge
import com.example.ui.components.formatMxn
import com.example.ui.overlay.verdictColor
import com.example.ui.theme.VerdictAceptaColor
import com.example.ui.theme.VerdictNelColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun OffersScreen(
  offers: List<OfferEntity>,
  rejectionStreak: Int,
  rules: RuleConfig,
  selectedDateIso: String = "",
  availableDates: List<String> = emptyList(),
  todayIso: String = selectedDateIso,
  onSelectDate: (String) -> Unit = {},
  onRecordDecision: (Long, DriverDecision) -> Unit,
  onCopyLog: () -> Unit
) {
  val dateChoices = if (availableDates.isNotEmpty()) {
    availableDates
  } else if (selectedDateIso.isNotBlank()) {
    listOf(selectedDateIso)
  } else {
    emptyList()
  }
  val selectedDateLabel = formatHistoryDateLabel(selectedDateIso, todayIso)
  val isTodaySelected = selectedDateIso.isBlank() || selectedDateIso == todayIso

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.fillMaxSize()
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant,
      modifier = Modifier
        .widthIn(max = 600.dp)
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      shape = RoundedCornerShape(14.dp)
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
      ) {
        if (dateChoices.size > 1) {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("offers_day_selector")
          ) {
            items(dateChoices, key = { it }) { dateIso ->
              val label = formatHistoryDateLabel(dateIso, todayIso)
              FilterChip(
                selected = dateIso == selectedDateIso,
                onClick = { onSelectDate(dateIso) },
                label = { Text(label) },
                modifier = Modifier.testTag("offers_day_chip_$dateIso")
              )
            }
          }
        }
        Row(
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = if (isTodaySelected) {
              "Ofertas de hoy: ${offers.size}"
            } else {
              "Ofertas ($selectedDateLabel): ${offers.size}"
            },
            style = MaterialTheme.typography.titleMedium
          )
          Text(
            text = if (rules.rejectionStreakEnabled) {
              "Racha rechazos: $rejectionStreak / ${rules.maxConsecutiveRejections}"
            } else {
              "Racha rechazos: $rejectionStreak"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
          )
        }
        OutlinedButton(
          onClick = onCopyLog,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("offers_copy_log_button")
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
          Spacer(Modifier.width(6.dp))
          Text(if (isTodaySelected) "Copiar registro" else "Copiar registro ($selectedDateLabel)")
        }
      }
    }

    if (offers.isEmpty()) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .padding(24.dp)
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Outlined.ReceiptLong,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
          )
          Spacer(Modifier.height(12.dp))
          Text(
            text = if (isTodaySelected) "Sin ofertas registradas hoy" else "Sin ofertas en $selectedDateLabel",
            style = MaterialTheme.typography.titleLarge
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = if (isTodaySelected) {
              "Cuando aparezca una oferta de DiDi en pantalla, aparecerá aquí con su veredicto."
            } else {
              "No hay ofertas guardadas para esa fecha."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
      ) {
        items(offers, key = { it.id }) { offer ->
          OfferItemCard(
            offer = offer,
            onDecision = { decision -> onRecordDecision(offer.id, decision) },
            modifier = Modifier
              .widthIn(max = 600.dp)
              .fillMaxWidth()
          )
        }
      }
    }
  }
}

internal fun formatHistoryDateLabel(dateIso: String, todayIso: String): String {
  if (dateIso.isBlank() || dateIso == todayIso) return "Hoy"
  return runCatching {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val todayDate = isoFmt.parse(todayIso)
    val targetDate = isoFmt.parse(dateIso)
    if (todayDate != null && targetDate != null) {
      val cal = Calendar.getInstance().apply {
        time = todayDate
        add(Calendar.DAY_OF_YEAR, -1)
      }
      if (isoFmt.format(cal.time) == dateIso) {
        return "Ayer"
      }
      SimpleDateFormat("EEE d MMM", Locale.forLanguageTag("es-MX")).format(targetDate)
        .replaceFirstChar { it.uppercase() }
    } else {
      dateIso
    }
  }.getOrDefault(dateIso)
}

@Composable
private fun OfferItemCard(
  offer: OfferEntity,
  onDecision: (DriverDecision) -> Unit,
  modifier: Modifier = Modifier
) {
  val verdict = runCatching { Verdict.valueOf(offer.verdictName) }.getOrDefault(Verdict.SIN_REGLA)
  val decision = runCatching { DriverDecision.valueOf(offer.driverDecisionName) }
    .getOrDefault(DriverDecision.PENDING)
  val timeText = SimpleDateFormat("HH:mm", Locale.US).format(Date(offer.timestampMillis))

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, verdictColor(verdict).copy(alpha = 0.7f)),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = formatMxn(offer.fareMxn),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
          )
          Spacer(Modifier.width(8.dp))
          val tripKmText = if (offer.tripKm > 0.0) {
            "${String.format(Locale.US, "%.1f", offer.tripKm)} km"
          } else {
            "km no disponible"
          }
          Text(
            text = "$tripKmText · $timeText",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        VerdictBadge(verdict = verdict)
      }

      Spacer(Modifier.height(6.dp))
      Text(
        text = offer.reason,
        style = MaterialTheme.typography.bodyMedium
      )
      if (offer.isRiskZone) {
        Spacer(Modifier.height(4.dp))
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = VerdictNelColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, VerdictNelColor.copy(alpha = 0.6f))
        ) {
          Text(
            text = "Zona de riesgo",
            style = MaterialTheme.typography.labelSmall,
            color = VerdictNelColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }
      if (!offer.pickupAddress.isNullOrBlank() || !offer.destinationZone.isNullOrBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
          text = buildString {
            offer.pickupAddress?.let { append("Recogida: $it") }
            if (!offer.pickupAddress.isNullOrBlank() && !offer.destinationZone.isNullOrBlank()) append(" -> ")
            offer.destinationZone?.let { append("Destino: $it") }
          },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
      Spacer(Modifier.height(4.dp))
      val perKmText = if (offer.tripKm > 0.0) {
        val perKm = offer.effectivePerKmMxn ?: (offer.fareMxn / offer.tripKm)
        "$${String.format(Locale.US, "%.1f", perKm)}/km"
      } else {
        "$/km no disponible"
      }
      val profitText = offer.estimatedProfitMxn?.let {
        "Ganancia est.: ${formatMxn(it)}"
      } ?: "Ganancia est.: s/d"
      Text(
        text = "$profitText · $perKmText · ${offer.sourceMethod}" +
          (offer.surgeMultiplier?.let { " · ${it}x" } ?: ""),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(Modifier.height(8.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        FilterChip(
          selected = decision == DriverDecision.ACCEPTED,
          onClick = { onDecision(DriverDecision.ACCEPTED) },
          leadingIcon = { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("Aceptada") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VerdictAceptaColor.copy(alpha = 0.2f),
            selectedLabelColor = VerdictAceptaColor,
            selectedLeadingIconColor = VerdictAceptaColor
          ),
          modifier = Modifier.testTag("offer_accept_chip_${offer.id}")
        )
        FilterChip(
          selected = decision == DriverDecision.REJECTED,
          onClick = { onDecision(DriverDecision.REJECTED) },
          leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("Rechazada") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VerdictNelColor.copy(alpha = 0.2f),
            selectedLabelColor = VerdictNelColor,
            selectedLeadingIconColor = VerdictNelColor
          ),
          modifier = Modifier.testTag("offer_reject_chip_${offer.id}")
        )
        if (decision == DriverDecision.PENDING) {
          Text(
            text = "Sin decidir",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }
  }
}
