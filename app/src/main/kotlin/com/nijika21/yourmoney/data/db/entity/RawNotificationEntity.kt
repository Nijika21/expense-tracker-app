package com.nijika21.yourmoney.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification

@Entity(
    tableName = "raw_notification",
    indices = [
        Index(value = ["contentHash"]),
        Index(value = ["packageName", "postTime"]),
        Index(value = ["parseState"]),
        /**
         * **Unique**, and it replaces the standalone `sbnKey` index because it
         * covers the same prefix lookups. This pair is the re-post rule of §3.6:
         * `CaptureRepository` checks it and then inserts, which two coroutines
         * could both pass. `@Insert(onConflict = IGNORE)` could never catch that
         * — the primary key is a fresh UUID, so there was no conflict to ignore.
         */
        Index(value = ["sbnKey", "contentHash"], unique = true),
    ],
)
data class RawNotificationEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val sbnKey: String,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val postTime: Long,
    val contentHash: String,
    val parseState: String,
    val parserId: String? = null,
    val receivedAt: Long,
)

fun RawNotificationEntity.toDomain(): RawNotification = RawNotification(
    id = id,
    packageName = packageName,
    sbnKey = sbnKey,
    title = title,
    text = text,
    bigText = bigText,
    postTime = postTime,
    contentHash = contentHash,
    parseState = ParseState.valueOf(parseState),
    parserId = parserId,
    receivedAt = receivedAt,
)

fun RawNotification.toEntity(): RawNotificationEntity = RawNotificationEntity(
    id = id,
    packageName = packageName,
    sbnKey = sbnKey,
    title = title,
    text = text,
    bigText = bigText,
    postTime = postTime,
    contentHash = contentHash,
    parseState = parseState.name,
    parserId = parserId,
    receivedAt = receivedAt,
)
