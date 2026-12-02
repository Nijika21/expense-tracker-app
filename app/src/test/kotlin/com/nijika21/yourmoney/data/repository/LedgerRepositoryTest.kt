package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.entity.TransactionEntity
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.time.FixedTimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** §8.4's "Simpan Perubahan" write — column-scoped, editedAt-stamped, skip-when-clean. */
class LedgerRepositoryTest {

    private val zone = ZoneId.of("Asia/Jakarta")
    private val start = Instant.parse("2026-09-15T02:00:00Z") // 09:00 WIB

    private fun ledger(): Triple<LedgerRepository, FakeTransactionDao, FixedTimeProvider> {
        val daos = FakeTransactionDao()
        val time = FixedTimeProvider(start, zone)
        val repo = LedgerRepository(
            walletDao = FakeWalletDao(),
            transactionDao = daos,
            reconcileDao = FakeReconcileDao(),
            time = time,
        )
        return Triple(repo, daos, time)
    }

    private fun seedRow(
        daos: FakeTransactionDao,
        time: FixedTimeProvider,
        walletId: String = "TUNAI",
        waktu: Long = time.nowMillis(),
        tanggalTransaksi: Long? = null,
        catatan: String? = null,
        deleted: Boolean = false,
    ): String {
        val id = "tx-edit"
        daos.rows[id] = TransactionEntity(
            id = id,
            jenis = Jenis.KELUAR.name,
            nominal = 15_000,
            waktu = waktu,
            walletId = walletId,
            walletTujuanId = null,
            keterangan = "Indomaret",
            catatan = catatan,
            sumber = Sumber.MANUAL.name,
            matchState = null,
            dupState = null,
            groupId = null,
            tanggalTransaksi = tanggalTransaksi,
            createdAt = waktu,
            editedAt = null,
            deletedAt = if (deleted) waktu else null,
        )
        return id
    }

    @Test
    fun `writes wallet, the waktu couple and the note and stamps editedAt`() = runTest {
        val (repo, daos, time) = ledger()
        val id = seedRow(daos, time, walletId = "TUNAI")
        time.advanceMillis(60_000)

        repo.updateUserEdits(
            id = id,
            walletId = "BCA",
            waktu = time.nowMillis() - 10_000,
            tanggalTransaksi = 5,
            catatan = "beli es",
        )

        val row = daos.byId(id)!!
        assertEquals("BCA", row.walletId)
        assertEquals(time.nowMillis() - 10_000, row.waktu)
        assertEquals(5L, row.tanggalTransaksi)
        assertEquals("beli es", row.catatan)
        assertEquals(time.nowMillis(), row.editedAt)
    }

    @Test
    fun `clears the note when the cleaned draft is blank`() = runTest {
        val (repo, daos, time) = ledger()
        val id = seedRow(daos, time, catatan = "isi lama")

        repo.updateUserEdits(id = id, walletId = "TUNAI", waktu = time.nowMillis(), tanggalTransaksi = null, catatan = "   ")

        assertNull(daos.byId(id)!!.catatan)
        assertNotNull(daos.byId(id)!!.editedAt)
    }

    @Test
    fun `identical edit writes nothing, so editedAt stays null`() = runTest {
        val (repo, daos, time) = ledger()
        val id = seedRow(daos, time, walletId = "TUNAI", catatan = "tetap")

        val stored = daos.byId(id)!!
        repo.updateUserEdits(
            id = id,
            walletId = stored.walletId,
            waktu = stored.waktu,
            tanggalTransaksi = stored.tanggalTransaksi,
            catatan = " tetap ",
        )

        assertNull(daos.byId(id)!!.editedAt)
    }

    @Test
    fun `a hard-deleted row is protected from edits`() = runTest {
        val (repo, daos, time) = ledger()
        val id = seedRow(daos, time, deleted = true)

        repo.updateUserEdits(id = id, walletId = "BCA", waktu = 1, tanggalTransaksi = 2, catatan = "x")

        val row = daos.byId(id)!!
        assertEquals("TUNAI", row.walletId)
        assertNull(row.editedAt)
    }
}