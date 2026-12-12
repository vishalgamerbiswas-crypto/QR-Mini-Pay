package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM qr_history ORDER BY createdAtMillis DESC")
    fun observeAllHistory(): Flow<List<QrHistoryEntity>>

    @Query("SELECT COUNT(*) FROM qr_history")
    fun observeHistoryCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM qr_history WHERE createdDateIst = :todayDateIst")
    fun observeTodayCount(todayDateIst: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: QrHistoryEntity): Long

    @Query("DELETE FROM qr_history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM qr_history")
    suspend fun clearAllHistory()

    @Query("SELECT * FROM upi_profiles WHERE id = 'default' LIMIT 1")
    fun observeDefaultProfile(): Flow<UpiProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UpiProfileEntity)
}
