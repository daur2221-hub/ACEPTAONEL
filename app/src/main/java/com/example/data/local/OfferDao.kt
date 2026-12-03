package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface OfferDao {
  @Query("SELECT * FROM offers WHERE dateIso = :dateIso ORDER BY timestampMillis DESC")
  fun observeOffersForDay(dateIso: String): Flow<List<OfferEntity>>

  @Query("SELECT DISTINCT dateIso FROM offers ORDER BY dateIso DESC LIMIT 30")
  fun observeOfferDates(): Flow<List<String>>

  @Query("SELECT * FROM offers ORDER BY timestampMillis DESC LIMIT 500")
  fun observeRecentOffers(): Flow<List<OfferEntity>>

  @Query("SELECT * FROM offers WHERE id = :id LIMIT 1")
  suspend fun getOfferById(id: Long): OfferEntity?

  @Query("SELECT * FROM offers WHERE dateIso = :dateIso ORDER BY timestampMillis DESC LIMIT 1")
  suspend fun getLatestOfferForDay(dateIso: String): OfferEntity?

  @Query("SELECT * FROM offers WHERE dateIso = :dateIso ORDER BY timestampMillis DESC LIMIT 20")
  suspend fun getRecentOffersForDay(dateIso: String): List<OfferEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOffer(offer: OfferEntity): Long

  @Update
  suspend fun updateOffer(offer: OfferEntity)

  @Query("UPDATE offers SET driverDecisionName = :decisionName WHERE id = :offerId")
  suspend fun updateDecision(offerId: Long, decisionName: String)
}
