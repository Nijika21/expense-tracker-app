package com.nijika21.yourmoney.domain.model

enum class Sumber { OTOMATIS, MANUAL }

/** Transfer-matching lifecycle state. */
enum class MatchState {
    PENDING,
    MATCHED,
    UNMATCHED,
}

/** Duplicate-detection lifecycle state (`null` = unexamined). */
enum class DupState {
    MUNGKIN,
    BUKAN,
    DUPLIKAT,
}

/** Shared-expense ("talangan") lifecycle state (`null` = regular transaction). */
enum class TalanganState {
    OPEN,
    SETTLED,
}

/** Single ledger transaction; [nominal] and [biayaAdmin] are non-negative whole rupiah. */
data class Transaction(
    val id: String,
    val jenis: Jenis,
    val nominal: Long,
    val biayaAdmin: Long = 0L,
    val waktu: Long,
    val walletId: String,
    val walletTujuanId: String? = null,
    val keterangan: String,
    val catatan: String? = null,
    val sumber: Sumber,
    val parserId: String? = null,
    val parserVersion: Int? = null,
    val rawNotificationId: String? = null,
    val matchState: MatchState? = null,
    val dupState: DupState? = null,
    val groupId: String? = null,
    val categoryId: String? = null,
    val talanganState: TalanganState? = null,
    val talanganRefId: String? = null,
    /** Epoch day the money actually moved when different from the log day. */
    val tanggalTransaksi: Long? = null,
    val originalAmount: Long? = null,
    val rateSnapshot: Long? = null,
    val createdAt: Long,
    val editedAt: Long? = null,
    val deletedAt: Long? = null,
) {
    init {
        require(nominal >= 0) { "nominal must be non-negative, was $nominal" }
        require(biayaAdmin >= 0) { "biayaAdmin must be non-negative, was $biayaAdmin" }
    }

    /** True when `PINDAH_DOMPET` has a destination wallet and non-transfers do not. */
    val movesMoneyCoherently: Boolean
        get() = if (jenis == Jenis.PINDAH_DOMPET) walletTujuanId != null else walletTujuanId == null

    val isDeleted: Boolean get() = deletedAt != null
}
