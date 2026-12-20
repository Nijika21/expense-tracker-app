package com.nijika21.yourmoney

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.nijika21.yourmoney.data.db.MIGRATION_7_8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Migration7To8Test {

    @Test
    fun `MIGRATION_7_8 preserves existing v7 wallet and transaction rows and adds v8 schema`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val dbName = "migration_7_8_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(7) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS wallet (
                        id TEXT NOT NULL PRIMARY KEY,
                        nama TEXT NOT NULL,
                        jenis TEXT NOT NULL,
                        terhubung INTEGER NOT NULL,
                        saldoAwal INTEGER NOT NULL,
                        urutan INTEGER NOT NULL,
                        packageHint TEXT DEFAULT NULL,
                        aktif INTEGER NOT NULL DEFAULT 1,
                        reportedBalance INTEGER DEFAULT NULL,
                        reportedBalanceAt INTEGER DEFAULT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transaction` (
                        id TEXT NOT NULL PRIMARY KEY,
                        jenis TEXT NOT NULL,
                        nominal INTEGER NOT NULL,
                        biayaAdmin INTEGER NOT NULL DEFAULT 0,
                        waktu INTEGER NOT NULL,
                        walletId TEXT NOT NULL,
                        walletTujuanId TEXT,
                        keterangan TEXT NOT NULL,
                        catatan TEXT,
                        sumber TEXT NOT NULL,
                        parserId TEXT,
                        parserVersion INTEGER,
                        rawNotificationId TEXT,
                        matchState TEXT,
                        dupState TEXT,
                        groupId TEXT,
                        categoryId TEXT DEFAULT NULL,
                        talanganState TEXT DEFAULT NULL,
                        talanganRefId TEXT DEFAULT NULL,
                        tanggalTransaksi INTEGER,
                        createdAt INTEGER NOT NULL,
                        editedAt INTEGER,
                        deletedAt INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO wallet (id, nama, jenis, terhubung, saldoAwal, urutan, aktif)
                    VALUES ('jago', 'Bank Jago', 'BANK', 1, 500000, 5, 1)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `transaction` (id, jenis, nominal, biayaAdmin, waktu, walletId, keterangan, sumber, createdAt)
                    VALUES ('tx-v7', 'KELUAR', 75000, 0, 1700000000000, 'jago', 'Belanja Lama', 'MANUAL', 1700000000000)
                    """.trimIndent(),
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build(),
        )
        val db = helper.writableDatabase
        MIGRATION_7_8.migrate(db)

        db.query("SELECT id, nama, saldoAwal, currencyCode, exchangeRateToIdr, parentWalletId FROM wallet WHERE id = 'jago'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("jago", c.getString(0))
            assertEquals("Bank Jago", c.getString(1))
            assertEquals(500_000L, c.getLong(2))
            assertEquals("IDR", c.getString(3))
            assertEquals(1L, c.getLong(4))
            assertTrue(c.isNull(5))
        }

        db.query("SELECT id, nominal, keterangan, originalAmount, rateSnapshot FROM `transaction` WHERE id = 'tx-v7'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("tx-v7", c.getString(0))
            assertEquals(75_000L, c.getLong(1))
            assertEquals("Belanja Lama", c.getString(2))
            assertTrue(c.isNull(3))
            assertTrue(c.isNull(4))
        }

        val tables = mutableSetOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
            while (c.moveToNext()) tables += c.getString(0)
        }
        assertTrue("recurring_bill" in tables)

        val indexes = mutableSetOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type='index'").use { c ->
            while (c.moveToNext()) indexes += c.getString(0)
        }
        assertTrue("index_wallet_parentWalletId" in indexes)
        assertTrue("index_recurring_bill_aktif_dueDayOfMonth" in indexes)

        helper.close()
        context.deleteDatabase(dbName)
    }
}
