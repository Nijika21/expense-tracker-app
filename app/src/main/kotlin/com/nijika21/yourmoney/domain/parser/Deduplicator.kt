package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.Transaction

/** Two-tier duplicate detector: auto-merge within 20s (same source), ask user within 60s. */
object Deduplicator {

    const val AUTO_MERGE_MILLIS: Long = 20_000
    const val WINDOW_MILLIS: Long = 60_000

    enum class Verdict {
        AUTO_MERGE,
        ASK,
    }

    /** Returns the closest earlier twin for [row] within [WINDOW_MILLIS], or null. */
    fun findEarlierTwin(row: Transaction, others: Collection<Transaction>): Transaction? {
        if (!isOpenToFlagging(row)) return null
        return others.asSequence()
            .filter { other ->
                other.id != row.id &&
                    other.deletedAt == null &&
                    isEarlier(other, row) &&
                    row.waktu - other.waktu <= WINDOW_MILLIS &&
                    other.walletId == row.walletId &&
                    other.walletTujuanId == row.walletTujuanId &&
                    other.nominal == row.nominal &&
                    other.jenis == row.jenis &&
                    !sameRaw(other, row)
            }
            .maxWithOrNull(compareBy({ it.waktu }, { it.id }))
    }

    private fun isEarlier(candidate: Transaction, row: Transaction): Boolean =
        candidate.waktu < row.waktu ||
            (candidate.waktu == row.waktu && candidate.id < row.id)

    /** Auto-merges only when both rows share the same source and arrive within [AUTO_MERGE_MILLIS]. */
    fun verdictFor(row: Transaction, twin: Transaction): Verdict =
        if (row.sumber == twin.sumber && row.waktu - twin.waktu <= AUTO_MERGE_MILLIS) {
            Verdict.AUTO_MERGE
        } else {
            Verdict.ASK
        }

    /** Flags [row] as a possible duplicate while keeping it counted in totals. */
    fun flag(row: Transaction, twin: Transaction, groupId: String, now: Long): Transaction {
        require(twin.id != row.id) { "a row cannot be its own duplicate" }
        return row.copy(
            dupState = DupState.MUNGKIN,
            groupId = row.groupId ?: groupId,
            editedAt = now,
        )
    }

    /** Soft-deletes [row] as a confirmed duplicate while keeping its audit trail. */
    fun confirm(row: Transaction, groupId: String?, now: Long): Transaction =
        row.copy(
            dupState = DupState.DUPLIKAT,
            groupId = row.groupId ?: groupId,
            deletedAt = now,
            editedAt = now,
        )

    /** Marks [row] as distinct so the repair pass never asks about it again. */
    fun reject(row: Transaction, now: Long): Transaction =
        row.copy(dupState = DupState.BUKAN, editedAt = now)

    private fun isOpenToFlagging(row: Transaction): Boolean =
        row.deletedAt == null && row.dupState == null

    private fun sameRaw(a: Transaction, b: Transaction): Boolean =
        a.rawNotificationId != null && a.rawNotificationId == b.rawNotificationId
}
