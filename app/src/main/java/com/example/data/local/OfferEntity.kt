package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "offers")
data class OfferEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val dateIso: String,
  val timestampMillis: Long,
  val fareMxn: Double,
  val tripKm: Double,
  val pickupMinutes: Int?,
  val pickupKm: Double?,
  val tripMinutes: Int?,
  val pickupAddress: String? = null,
  val destinationZone: String?,
  val isRiskZone: Boolean = false,
  val surgeMultiplier: Double? = null,
  val verdictName: String,
  val reason: String,
  val estimatedProfitMxn: Double?,
  val effectivePerKmMxn: Double?,
  val driverDecisionName: String,
  val sourceMethod: String,
  val appVersion: String = "",
  val rawText: String
)
