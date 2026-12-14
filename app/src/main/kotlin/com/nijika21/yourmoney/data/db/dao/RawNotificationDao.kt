package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import kotlinx.coroutines.flow.Flow

data class PackageCount(val packageName: String, val jumlah: Int)

@Dao
interface RawNotificationDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(raw: RawNotificationEntity): Long

    @Query("SELECT * FROM raw_notification ORDER BY postTime DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<RawNotificationEntity>>

    @Query(
        """
        SELECT * FROM raw_notification
        WHERE parseState = :state
        ORDER BY postTime DESC
        LIMIT :limit
        """,
    )
    fun observeByState(state: String, limit: Int): Flow<List<RawNotificationEntity>>

    /** Oldest-first parse queue so transfer pairs arrive in chronological order. */
    @Query(
        """
        SELECT * FROM raw_notification
        WHERE parseState = :state
        ORDER BY postTime ASC
        LIMIT :limit
        """,
    )
    suspend fun byState(state: String, limit: Int): List<RawNotificationEntity>

    @Query("SELECT COUNT(*) FROM raw_notification")
    fun observeCount(): Flow<Long>

    /** Unread notification counts per package since [since] for Dompet status indicators. */
    @Query(
        """
        SELECT packageName, COUNT(*) AS jumlah
        FROM raw_notification
        WHERE parseState = :state AND postTime >= :since
        GROUP BY packageName
        """,
    )
    fun observeCountByPackage(state: String, since: Long): Flow<List<PackageCount>>

    @Query("UPDATE raw_notification SET parseState = :state, parserId = :parserId WHERE id = :id")
    suspend fun markState(id: String, state: String, parserId: String?)

    /** Retention purge; raw notifications are the only rows ever hard-deleted. */
    @Query("DELETE FROM raw_notification WHERE receivedAt < :cutoff")
    suspend fun purgeOlderThan(cutoff: Long): Int

    @Query("DELETE FROM raw_notification")
    suspend fun deleteAll()
}
