package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "day_summaries")
data class DaySummaryEntity(
  @PrimaryKey val dateIso: String,
  val grossMxn: Double = 0.0,
  val cashMxn: Double = 0.0,
  val cardMxn: Double = 0.0,
  val taxesMxn: Double = 0.0,
  val tripsCount: Int = 0,
  val durationMinutes: Int = 0,
  val realKm: Double = 0.0,
  val gasSpentMxn: Double = 0.0,
  val gasLitersUsed: Double = 0.0,
  val configuredKmPerLiter: Double = 35.0,
  val configuredCostPerKmMxn: Double = 0.7,
  val dailyNetGoalMxn: Double = 700.0,
  val dailyWorkHoursGoal: Int = 8,
  val shiftActive: Boolean = false,
  val shiftStartedAtMillis: Long? = null
) {
  val realKmPerLiter: Double
    get() = when {
      realKm > 0.0 && gasLitersUsed > 0.0 -> realKm / gasLitersUsed
      else -> configuredKmPerLiter
    }

  val effectiveCostPerKmMxn: Double
    get() = when {
      realKm > 0.0 && gasSpentMxn > 0.0 -> gasSpentMxn / realKm
      else -> configuredCostPerKmMxn
    }

  val netMxn: Double
    get() = grossMxn - gasSpentMxn - taxesMxn

  val hourlyNetMxn: Double
    get() = if (durationMinutes > 0) netMxn / (durationMinutes / 60.0) else 0.0

  val goalHourlyNetMxn: Double
    get() = if (dailyWorkHoursGoal > 0) dailyNetGoalMxn / dailyWorkHoursGoal else 88.0
}
