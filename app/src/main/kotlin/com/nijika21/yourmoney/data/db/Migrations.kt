package com.nijika21.yourmoney.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 1 → 2: split `dupState` out of `matchState` and enforce unique raw/tx indexes after cleanup. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN dupState TEXT")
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

        // Soft-delete duplicate rows per rawNotificationId and detach losing rows before indexing.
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
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_transaction_matchState_waktu " +
                "ON `transaction` (matchState, waktu)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_dupState ON `transaction` (dupState)")

        // Deduplicate raw notifications before enforcing `(sbnKey, contentHash)` uniqueness.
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

/** 2 → 3: add nullable `tanggalTransaksi` (epoch day) for back-dated manual transactions. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN tanggalTransaksi INTEGER")
    }
}

/** 3 → 4: add non-negative `biayaAdmin` defaulting to 0. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transaction` ADD COLUMN biayaAdmin INTEGER NOT NULL DEFAULT 0")
    }
}

/** 4 → 5: add `aktif` soft-archive flag to wallets, defaulting existing rows to active. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE wallet ADD COLUMN aktif INTEGER NOT NULL DEFAULT 1")
    }
}

/** 5 → 6: add user custom parser rules, capture gap log, and optional bank-reported balance hints. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_parser_rule (
                id TEXT NOT NULL PRIMARY KEY,
                walletId TEXT NOT NULL,
                packageName TEXT NOT NULL,
                titleContains TEXT,
                templatePattern TEXT NOT NULL,
                action TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_custom_parser_rule_packageName_walletId " +
                "ON custom_parser_rule (packageName, walletId)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS capture_gap (
                id TEXT NOT NULL PRIMARY KEY,
                startedAt INTEGER NOT NULL,
                endedAt INTEGER,
                reason TEXT NOT NULL,
                dismissed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_capture_gap_startedAt ON capture_gap (startedAt)")
        db.execSQL("ALTER TABLE wallet ADD COLUMN reportedBalance INTEGER DEFAULT NULL")
        db.execSQL("ALTER TABLE wallet ADD COLUMN reportedBalanceAt INTEGER DEFAULT NULL")
    }
}
