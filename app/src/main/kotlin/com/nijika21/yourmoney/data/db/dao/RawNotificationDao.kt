package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import kotlinx.coroutines.flow.Flow

/** How many captured notifications one package accounts for. */
data class PackageCount(val packageName: String, val jumlah: Int)

@Dao
interface RawNotificationDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(raw: RawNotificationEntity): Long

    /** §3.6: same sbn key + identical content is a re-post, not a new event. */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM raw_notification
            WHERE sbnKey = :sbnKey AND contentHash = :contentHash
        )
        """,
    )
    suspend fun existsBySbnKeyAndHash(sbnKey: String, contentHash: String): Boolean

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

    /**
     * The parse queue. Oldest first, deliberately: the transfer matcher pairs a
     * row against ones already written, so replaying a backlog in the order it
     * arrived reproduces what live parsing would have done. Newest-first would
     * hand the matcher the second half of a pair before the first.
     */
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

    @Query("SELECT COUNT(*) FROM raw_notification WHERE packageName = :packageName")
    suspend fun countForPackage(packageName: String): Long

    /**
     * Unread notifications per package, for Dompet's wallet status dot.
     *
     * Grouped rather than filtered per wallet because one wallet owns several
     * packages (`SourceRegistry.packagesFor`) — one read covers every wallet
     * and the attribution happens in Kotlin, where that mapping lives.
     *
     * [since] windows the result deliberately. Drift that still matters keeps
     * producing unreadable notifications, so the window refreshes itself,
     * while a single unrecognised advert from months ago ages out instead of
     * pinning a wallet's dot amber for good.
     */
    @Query(
        """
        SELECT packageName, COUNT(*) AS jumlah
        FROM raw_notification
        WHERE parseState = :state AND postTime >= :since
        GROUP BY packageName
        """,
    )
    fun observeCountByPackage(state: String, since: Long): Flow<List<PackageCount>>

    @Query("SELECT * FROM raw_notification WHERE id = :id")
    suspend fun byId(id: String): RawNotificationEntity?

    @Query("UPDATE raw_notification SET parseState = :state, parserId = :parserId WHERE id = :id")
    suspend fun markState(id: String, state: String, parserId: String?)

    /** Retention purge (§3.3). Raws are the only rows ever hard-deleted. */
    @Query("DELETE FROM raw_notification WHERE receivedAt < :cutoff")
    suspend fun purgeOlderThan(cutoff: Long): Int
}
