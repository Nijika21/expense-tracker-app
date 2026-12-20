package com.nijika21.yourmoney.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.Transaction

/**
 * Table name is the SQL reserved word `transaction`, exactly as TDD §6.2
 * specifies. Room quotes it correctly, but any hand-written query must
 * backtick it — see [com.nijika21.yourmoney.data.db.dao.TransactionDao].
 */
@Entity(
    tableName = "transaction",
    indices = [
        Index(value = ["waktu"], orders = [Index.Order.DESC]),
        Index(value = ["walletId", "waktu"]),
        Index(value = ["walletTujuanId"]),
        Index(value = ["jenis"]),
        Index(value = ["groupId"]),
        /**
         * **Unique.** The pipeline's mutexes already stop two sweeps writing two
         * rows for one notification, but a lock only holds within one process —
         * this holds across process death and any future caller that forgets.
         * SQLite treats NULLs as distinct, so hand-logged rows (which have no
         * raw) are unaffected.
         */
        Index(value = ["rawNotificationId"], unique = true),
        /** Serves `openCandidates`, which runs at least twice per notification. */
        Index(value = ["matchState", "waktu"]),
        /** Serves `observeDuplicateQuestions` and the repair pass. */
        Index(value = ["dupState"]),
        Index(value = ["categoryId"]),
        Index(value = ["talanganState"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val jenis: String,
    val nominal: Long,
    @ColumnInfo(defaultValue = "0")
    val biayaAdmin: Long = 0L,
    val waktu: Long,
    val walletId: String,
    val walletTujuanId: String? = null,
    val keterangan: String,
    val catatan: String? = null,
    val sumber: String,
    val parserId: String? = null,
    val parserVersion: Int? = null,
    val rawNotificationId: String? = null,
    val matchState: String? = null,
    val dupState: String? = null,
    val groupId: String? = null,
    val categoryId: String? = null,
    val talanganState: String? = null,
    val talanganRefId: String? = null,
    val tanggalTransaksi: Long? = null,
    @ColumnInfo(defaultValue = "NULL") val originalAmount: Long? = null,
    @ColumnInfo(defaultValue = "NULL") val rateSnapshot: Long? = null,
    val createdAt: Long,
    val editedAt: Long? = null,
    val deletedAt: Long? = null,
)

fun TransactionEntity.toDomain(): Transaction = Transaction(
    id = id,
    jenis = Jenis.valueOf(jenis),
    nominal = nominal,
    biayaAdmin = biayaAdmin,
    waktu = waktu,
    walletId = walletId,
    walletTujuanId = walletTujuanId,
    keterangan = keterangan,
    catatan = catatan,
    sumber = Sumber.valueOf(sumber),
    parserId = parserId,
    parserVersion = parserVersion,
    rawNotificationId = rawNotificationId,
    // Resolved by lookup, never `valueOf`. This column is text precisely so a new
    // MatchState costs no migration — which means the schema version does not
    // change either, so an older build opens the database happily and then meets
    // a value it has never heard of. `valueOf` would throw inside a Room `Flow`
    // and take out every row in the query along with the screen, for one cell.
    // An unknown resolution reads as "unresolved", which every caller handles.
    matchState = matchState?.let { stored -> MatchState.entries.firstOrNull { it.name == stored } },
    dupState = dupState?.let { stored -> DupState.entries.firstOrNull { it.name == stored } },
    groupId = groupId,
    categoryId = categoryId,
    talanganState = talanganState?.let { stored -> TalanganState.entries.firstOrNull { it.name == stored } },
    talanganRefId = talanganRefId,
    tanggalTransaksi = tanggalTransaksi,
    originalAmount = originalAmount,
    rateSnapshot = rateSnapshot,
    createdAt = createdAt,
    editedAt = editedAt,
    deletedAt = deletedAt,
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    jenis = jenis.name,
    nominal = nominal,
    biayaAdmin = biayaAdmin,
    waktu = waktu,
    walletId = walletId,
    walletTujuanId = walletTujuanId,
    keterangan = keterangan,
    catatan = catatan,
    sumber = sumber.name,
    parserId = parserId,
    parserVersion = parserVersion,
    rawNotificationId = rawNotificationId,
    matchState = matchState?.name,
    dupState = dupState?.name,
    groupId = groupId,
    categoryId = categoryId,
    talanganState = talanganState?.name,
    talanganRefId = talanganRefId,
    tanggalTransaksi = tanggalTransaksi,
    originalAmount = originalAmount,
    rateSnapshot = rateSnapshot,
    createdAt = createdAt,
    editedAt = editedAt,
    deletedAt = deletedAt,
)
