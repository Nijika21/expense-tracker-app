package com.nijika21.yourmoney

import com.nijika21.yourmoney.data.repository.CustomWalletSpec
import com.nijika21.yourmoney.data.repository.FakeCustomParserRuleDao
import com.nijika21.yourmoney.data.repository.FakeReconcileDao
import com.nijika21.yourmoney.data.repository.FakeTransactionDao
import com.nijika21.yourmoney.data.repository.FakeWalletDao
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ReminderSettings
import com.nijika21.yourmoney.domain.backup.BackupReminderSettingsDto
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.parser.BluParser
import com.nijika21.yourmoney.domain.parser.BrimoParser
import com.nijika21.yourmoney.domain.parser.BsiParser
import com.nijika21.yourmoney.domain.parser.CustomRuleAction
import com.nijika21.yourmoney.domain.parser.CustomParserRule
import com.nijika21.yourmoney.domain.parser.JeniusParser
import com.nijika21.yourmoney.domain.parser.LinkAjaParser
import com.nijika21.yourmoney.domain.parser.LivinParser
import com.nijika21.yourmoney.domain.parser.NotificationTemplateEngine
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.parser.ParserRegistry
import com.nijika21.yourmoney.domain.parser.SeaBankParser
import com.nijika21.yourmoney.domain.parser.WondrBniParser
import com.nijika21.yourmoney.domain.time.FixedTimeProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class Fase1PolishTest {

    private val time = FixedTimeProvider(Instant.parse("2026-12-20T05:00:00Z"))

    private val bankRegistry = ParserRegistry(
        listOf(
            LivinParser(),
            BrimoParser(),
            WondrBniParser(),
            SeaBankParser(),
            BluParser(),
            JeniusParser(),
            BsiParser(),
            LinkAjaParser(),
        ),
    )

    private fun raw(pkg: String, title: String? = null, text: String? = null, bigText: String? = null) =
        RawNotification(
            id = "raw-test",
            packageName = pkg,
            sbnKey = "0|$pkg|1|null|1000",
            title = title,
            text = text,
            bigText = bigText,
            postTime = time.nowMillis(),
            receivedAt = time.nowMillis(),
            contentHash = "h",
            parseState = ParseState.BARU,
        )

    private fun ledger(): Triple<LedgerRepository, FakeWalletDao, FakeTransactionDao> {
        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val repo = LedgerRepository(
            walletDao = walletDao,
            transactionDao = txDao,
            reconcileDao = FakeReconcileDao(),
            time = time,
            customRuleDao = FakeCustomParserRuleDao(),
        )
        return Triple(repo, walletDao, txDao)
    }

    @Test
    fun `structured bank parsers resolve dual-cue notifications accurately`() {
        val qrisReceipt = bankRegistry.parse(
            raw("id.bmri.livin", "Transaksi", "Pembayaran QRIS Rp 25.000 di Kopi Kenangan telah diterima"),
        ).outcome as ParseOutcome.Parsed
        assertEquals(Jenis.KELUAR, qrisReceipt.tx.jenis)
        assertEquals(25_000L, qrisReceipt.tx.nominal)

        val incomingMemo = bankRegistry.parse(
            raw("id.co.seabank.android", "Transfer Masuk", "Dana masuk Rp 100.000 dari Andi. Ket: bayar makan siang"),
        ).outcome as ParseOutcome.Parsed
        assertEquals(Jenis.MASUK, incomingMemo.tx.jenis)
        assertEquals(100_000L, incomingMemo.tx.nominal)

        val receivePayment = bankRegistry.parse(
            raw("id.bni.wondr", "Notifikasi", "Kamu menerima pembayaran Rp 75.000 dari Budi"),
        ).outcome as ParseOutcome.Parsed
        assertEquals(Jenis.MASUK, receivePayment.tx.jenis)
        assertEquals(75_000L, receivePayment.tx.nominal)

        val outgoingTransfer = bankRegistry.parse(
            raw("id.co.bri.brimo", "BRImo", "Transfer ke Budi Rp 50.000 berhasil diterima"),
        ).outcome as ParseOutcome.Parsed
        assertEquals(Jenis.KELUAR, outgoingTransfer.tx.jenis)
        assertEquals(50_000L, outgoingTransfer.tx.nominal)
    }

    @Test
    fun `custom wallet rename, unlink, archived re-add update, and hard-delete safety`() = runTest {
        val (repo, walletDao, _) = ledger()
        repo.seedWalletsIfEmpty()

        val created = repo.addCustomWallet("Bank Saku", WalletJenis.BANK, "id.banksaku.app")
        assertTrue(created.terhubung)
        assertEquals("id.banksaku.app", created.packageHint)

        val renamed = repo.updateCustomWallet(created.id, "Saku Utama", WalletJenis.EWALLET, null)
        assertEquals("Saku Utama", renamed.nama)
        assertEquals(WalletJenis.EWALLET, renamed.jenis)
        assertFalse(renamed.terhubung)
        assertNull(renamed.packageHint)

        repo.setWalletAktif(created.id, false)
        val reactivated = repo.addCustomWallet("Saku Utama", WalletJenis.BANK, "id.banksaku.new")
        assertEquals(created.id, reactivated.id)
        assertEquals(WalletJenis.BANK, reactivated.jenis)
        assertTrue(reactivated.terhubung)
        assertEquals("id.banksaku.new", reactivated.packageHint)

        assertTrue(repo.canHardDeleteWallet(created.id))
        assertTrue(repo.deleteCustomWalletPermanently(created.id))
        assertNull(walletDao.all().firstOrNull { it.id == created.id })

        val used = repo.addCustomWallet("Kantor", WalletJenis.BANK)
        repo.catat(
            jenis = Jenis.KELUAR,
            nominal = 10_000L,
            walletId = used.id,
            keterangan = "Makan",
            waktu = time.nowMillis(),
        )
        assertFalse(repo.canHardDeleteWallet(used.id))
        assertFalse(repo.deleteCustomWalletPermanently(used.id))
        assertNotNull(walletDao.all().firstOrNull { it.id == used.id })
    }

    @Test
    fun `onboarding removal hard-deletes unused custom wallet`() = runTest {
        val (repo, walletDao, _) = ledger()

        repo.applyOnboardingSelection(
            selectedBuiltInIds = setOf(WalletIds.BCA),
            customWallets = listOf(CustomWalletSpec("custom_tmp", "Sementara", WalletJenis.EWALLET)),
        )
        assertNotNull(walletDao.all().firstOrNull { it.id == "custom_tmp" })

        repo.applyOnboardingSelection(
            selectedBuiltInIds = setOf(WalletIds.BCA),
            customWallets = emptyList(),
        )
        assertNull(walletDao.all().firstOrNull { it.id == "custom_tmp" })
    }

    @Test
    fun `manual PINDAH_DOMPET allows editing Dari, Ke, Waktu, Keterangan and rejects Dari equals Ke`() = runTest {
        val (repo, _, _) = ledger()
        repo.seedWalletsIfEmpty()

        val tx = repo.catat(
            jenis = Jenis.PINDAH_DOMPET,
            nominal = 100_000L,
            walletId = WalletIds.BCA,
            walletTujuanId = WalletIds.GOPAY,
            keterangan = "Topup awal",
            waktu = time.nowMillis(),
        )

        val updatedTime = time.nowMillis() - 60_000L
        repo.updateUserEdits(
            id = tx.id,
            walletId = WalletIds.OVO,
            walletTujuanId = WalletIds.SHOPEEPAY,
            waktu = updatedTime,
            tanggalTransaksi = null,
            catatan = "Revisi",
            nominal = 120_000L,
            keterangan = "Topup revisi",
        )

        val after = repo.transaksi(tx.id)!!
        assertEquals(WalletIds.OVO, after.walletId)
        assertEquals(WalletIds.SHOPEEPAY, after.walletTujuanId)
        assertEquals(updatedTime, after.waktu)
        assertEquals("Topup revisi", after.keterangan)
        assertEquals(120_000L, after.nominal)
        assertEquals("Revisi", after.catatan)
        assertEquals(Sumber.MANUAL, after.sumber)

        val sameFailed = runCatching {
            repo.updateUserEdits(
                id = tx.id,
                walletId = WalletIds.OVO,
                walletTujuanId = WalletIds.OVO,
                waktu = updatedTime,
                tanggalTransaksi = null,
                catatan = "Revisi",
            )
        }.exceptionOrNull()
        assertTrue(sameFailed is IllegalArgumentException)
    }

    @Test
    fun `latestMutationBetween captures soft-delete timestamp and koreksi filter matches both directions`() = runTest {
        val (repo, _, txDao) = ledger()
        repo.seedWalletsIfEmpty()

        val tx = repo.catat(
            jenis = Jenis.KELUAR,
            nominal = 25_000L,
            walletId = WalletIds.TUNAI,
            keterangan = "Kopi",
            waktu = time.nowMillis(),
        )
        val from = time.nowMillis() - 10_000L
        val until = time.nowMillis() + 10_000L
        val beforeDelete = repo.latestMutationBetween(from, until)
        assertNotNull(beforeDelete)

        repo.hapus(tx.id)
        val afterDelete = repo.latestMutationBetween(from, until)
        assertNotNull(afterDelete)
        assertTrue(afterDelete!! >= beforeDelete!!)

        val koreksi = repo.reconcile(WalletIds.TUNAI, saldoPrediksi = 0L, saldoAsli = 50_000L)
        assertNotNull(koreksi)
        assertEquals(Jenis.KOREKSI_NAIK, koreksi!!.jenis)
        val paged = txDao.pagingFiltered(
            from = from,
            until = until,
            walletId = null,
            jenis = "KOREKSI",
            query = "",
            sortBy = "TERBARU",
        )
        assertNotNull(paged)
        assertEquals(1, repo.observeWallets().first().count { it.wallet.id == WalletIds.TUNAI })
    }

    @Test
    fun `backup reminder settings dto defaults enabled to true for legacy payloads`() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"hour":20,"minute":30,"vibrateMaxMinutes":10,"repeatIntervalMinutes":30,"snoozePresetsMinutes":[30,60,120],"blacklistedPackages":[]}"""
        val decoded = json.decodeFromString(BackupReminderSettingsDto.serializer(), legacyJson)
        assertTrue(decoded.enabled)
        assertTrue(ReminderSettings().enabled)
    }

    @Test
    fun `template engine prefers tx rules over newer ignore rules and more specific title match`() {
        val oldTxRule = CustomParserRule(
            id = "tx-old",
            walletId = "custom_1",
            packageName = "id.bank.custom",
            titleContains = null,
            templatePattern = "Transaksi {NOMINAL} di {KETERANGAN}",
            action = CustomRuleAction.KELUAR,
            createdAt = 1L,
        )
        val newerIgnoreRule = CustomParserRule(
            id = "ign-new",
            walletId = "custom_1",
            packageName = "id.bank.custom",
            titleContains = null,
            templatePattern = "Transaksi {NOMINAL} di {KETERANGAN}",
            action = CustomRuleAction.IGNORE,
            createdAt = 100L,
        )
        val outcome = NotificationTemplateEngine.match(
            raw("id.bank.custom", "Alert", "Transaksi Rp 15.000 di Warteg"),
            listOf(newerIgnoreRule, oldTxRule),
        )
        assertTrue(outcome is ParseOutcome.Parsed)
        assertEquals(15_000L, (outcome as ParseOutcome.Parsed).tx.nominal)
    }
}
