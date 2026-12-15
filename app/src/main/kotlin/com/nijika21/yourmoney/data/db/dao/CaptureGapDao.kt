package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.CaptureGapEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CaptureGapDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(gap: CaptureGapEntity)

    @Query("SELECT * FROM capture_gap WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun latestOpen(): CaptureGapEntity?

    @Query("UPDATE capture_gap SET endedAt = :endedAt WHERE reason = :reason AND endedAt IS NULL")
    suspend fun closeOpenByReason(reason: String, endedAt: Long)

    @Query("SELECT * FROM capture_gap WHERE dismissed = 0 ORDER BY startedAt DESC LIMIT 1")
    fun observeLatestActive(): Flow<CaptureGapEntity?>

    @Query("SELECT * FROM capture_gap ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 10): Flow<List<CaptureGapEntity>>

    @Query("UPDATE capture_gap SET dismissed = 1 WHERE id = :id")
    suspend fun dismiss(id: String)

    @Query("UPDATE capture_gap SET dismissed = 1 WHERE dismissed = 0")
    suspend fun dismissAll()

    @Query("DELETE FROM capture_gap")
    suspend fun deleteAll()
}
