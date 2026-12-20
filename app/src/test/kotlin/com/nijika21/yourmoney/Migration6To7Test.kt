package com.nijika21.yourmoney

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.nijika21.yourmoney.data.db.MIGRATION_6_7
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Migration6To7Test {

    @Test
    fun `MIGRATION_6_7 preserves existing transaction data and adds v7 columns and tables`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val dbName = "migration_6_7_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(6) {
            override fun onCreate(db: SupportSQLiteDatabase) {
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
                        tanggalTransaksi INTEGER,
                        createdAt INTEGER NOT NULL,
                        editedAt INTEGER,
                        deletedAt INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `transaction` (id, jenis, nominal, biayaAdmin, waktu, walletId, keterangan, sumber, createdAt)
                    VALUES ('tx-existing', 'KELUAR', 42000, 0, 1700000000000, 'bca', 'Kopi Lama', 'MANUAL', 1700000000000)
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
        MIGRATION_6_7.migrate(db)

        db.query("SELECT id, nominal, keterangan, categoryId, talanganState, talanganRefId FROM `transaction` WHERE id = 'tx-existing'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("tx-existing", c.getString(0))
            assertEquals(42000L, c.getLong(1))
            assertEquals("Kopi Lama", c.getString(2))
            assertTrue(c.isNull(3))
            assertTrue(c.isNull(4))
            assertTrue(c.isNull(5))
        }

        val tables = mutableSetOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
            while (c.moveToNext()) tables += c.getString(0)
        }
        assertTrue("category" in tables)
        assertTrue("merchant_category_rule" in tables)
        assertTrue("monthly_budget" in tables)

        helper.close()
        context.deleteDatabase(dbName)
    }
}
