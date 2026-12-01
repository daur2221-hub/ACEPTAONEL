package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DaySummaryDao {
  @Query("SELECT * FROM day_summaries ORDER BY dateIso DESC")
  fun observeAllDays(): Flow<List<DaySummaryEntity>>

  @Query("SELECT * FROM day_summaries WHERE dateIso = :dateIso LIMIT 1")
  fun observeDay(dateIso: String): Flow<DaySummaryEntity?>

  @Query("SELECT * FROM day_summaries WHERE dateIso = :dateIso LIMIT 1")
  suspend fun getDay(dateIso: String): DaySummaryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDay(day: DaySummaryEntity)
}
