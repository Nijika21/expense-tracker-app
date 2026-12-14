package com.nijika21.yourmoney.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 1 → 2: split the duplicate question out of `matchState`, and make the
 * anti-duplicate rules the database's job instead of the code's.
 *
 * There is deliberately no `fallbackToDestructiveMigration` anywhere in this
 * project, so if anything here is wrong the app refuses to open rather than
 * quietly wiping the ledger. That is the right trade, and it is also why the
 * unique indexes below are preceded by a cleanup: `CREATE UNIQUE INDEX` on a
 * column that already contains duplicates **fails**, and a failed migration on
 * a database with no export path is exactly the disaster this comment exists to
 * prevent.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // --- 1. The duplicate question gets its own column ------------------
        //
        // `matchState` was carrying two unrelated state machines. Flagging a row
        // as a possible duplicate overwrote PENDING, so a row awaiting an answer
        // could never also be half of a transfer, and answering "not a
        // duplicate" could not restore what the flag had erased.
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN dupState TEXT")

        // Historical rows carry their duplicate verdict in the old column. Move
        // it across and clear the transfer slot: these rows are old, the 120 s
        // match window closed long ago, and inventing a PENDING for them would
        // put settled history back into the matcher.
        db.execSQL(
            """
            UPDATE `transaction`
            SET dupState = CASE matchState
                    WHEN 'MUNGKIN_DUPLIKAT' THEN 'MUNGKIN'
                    WHEN 'BUKAN_DUPLIKAT' THEN 'BUKAN'
                    WHEN 'DUPLICATE' THEN 'DUPLIKAT'
                END,
                matchState = NULL
            WHERE matchState IN ('MUNGKIN_DUPLIKAT', 'BUKAN_DUPLIKAT', 'DUPLICATE')
            """.trimIndent(),
        )

        // --- 2. Repair before constraining ---------------------------------
        //
        // Any duplicate already on disk is a real double-count produced by the
        // unserialized-pipeline race. Soft-delete every copy but the first, so
        // the money stops being counted twice AND the unique index can be built.
        // Soft, not hard: §6.4 says nothing in the ledger is ever removed, and
        // the survivors keep the audit trail.
        db.execSQL(
            """
            UPDATE `transaction`
            SET deletedAt = ${System.currentTimeMillis()}, dupState = 'DUPLIKAT'
            WHERE rawNotificationId IS NOT NULL
              AND deletedAt IS NULL
              AND rowid NOT IN (
                SELECT MIN(rowid) FROM `transaction`
                WHERE rawNotificationId IS NOT NULL AND deletedAt IS NULL
                GROUP BY rawNotificationId
              )
            """.trimIndent(),
        )

        // Soft-deleted rows still occupy the column, and a unique index does not
        // care that they are deleted — so uniqueness has to be over the whole
        // table. Rows that lost the cleanup above keep their raw id, which would
        // still collide, so they are detached from it. The link survives in
        // groupId and in the raw itself; nothing auditable is lost.
        db.execSQL(
            """
            UPDATE `transaction`
            SET rawNotificationId = NULL
            WHERE rawNotificationId IS NOT NULL
              AND rowid NOT IN (
                SELECT MIN(rowid) FROM `transaction`
                WHERE rawNotificationId IS NOT NULL
                GROUP BY rawNotificationId
              )
            """.trimIndent(),
        )

        db.execSQL("DROP INDEX IF EXISTS index_transaction_rawNotificationId")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_transaction_rawNotificationId " +
                "ON `transaction` (rawNotificationId)",
        )

        // --- 3. Indexes the hot queries were missing -------------------------
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_transaction_matchState_waktu " +
                "ON `transaction` (matchState, waktu)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_dupState ON `transaction` (dupState)")

        // --- 4. The re-post rule becomes a constraint ------------------------
        //
        // Raws are the one table where rows are ever physically removed (§3.3
        // retention), so a hard DELETE is in keeping here — and a duplicate raw
        // is a byte-identical copy of a notification we already stored.
        db.execSQL(
            """
            DELETE FROM raw_notification
            WHERE rowid NOT IN (
                SELECT MIN(rowid) FROM raw_notification GROUP BY sbnKey, contentHash
            )
            """.trimIndent(),
        )
        db.execSQL("DROP INDEX IF EXISTS index_raw_notification_sbnKey")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_raw_notification_sbnKey_contentHash " +
                "ON raw_notification (sbnKey, contentHash)",
        )
    }
}

/**
 * 2 → 3 (§8.3): one nullable `tanggalTransaksi` (epoch day) on `transaction`.
 *
 * `waktu` stays the figure day — hand-logged past entries are saved with
 * `waktu` = **today** so they count in "hari ini" — and the day the money
 * actually moved, when that is not the log day, lives in this column. Orphaned
 * and automatic rows never set it (NULL), so no backfill is needed: existing
 * rows keep counting exactly as they did on schema 2, and only new hand-logged
 * back-dates use the column.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN tanggalTransaksi INTEGER")
    }
}

/**
 * 3 → 4: non-negative `biayaAdmin` (admin fee / tax) on `transaction`.
 * Defaults to 0 so existing rows keep identical balances and totals.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN biayaAdmin INTEGER NOT NULL DEFAULT 0")
    }
}
