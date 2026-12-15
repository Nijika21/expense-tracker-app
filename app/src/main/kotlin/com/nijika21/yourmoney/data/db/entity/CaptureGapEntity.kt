package com.nijika21.yourmoney.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CaptureGapReason {
    LISTENER_DISCONNECTED,
    ACCESS_REVOKED,
    HEARTBEAT_STALE,
}

@Entity(
    tableName = "capture_gap",
    indices = [Index(value = ["startedAt"])],
)
data class CaptureGapEntity(
    @PrimaryKey val id: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val reason: String,
    @ColumnInfo(defaultValue = "0") val dismissed: Boolean = false,
)
