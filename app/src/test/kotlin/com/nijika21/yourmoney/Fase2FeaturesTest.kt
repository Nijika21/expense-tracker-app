package com.nijika21.yourmoney

import com.nijika21.yourmoney.data.repository.FakeCustomParserRuleDao
import com.nijika21.yourmoney.data.repository.FakeReconcileDao
import com.nijika21.yourmoney.data.repository.FakeTransactionDao
import com.nijika21.yourmoney.data.repository.FakeWalletDao
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.domain.backup.BackupBudgetDto
import com.nijika21.yourmoney.domain.backup.BackupCategoryDto
import com.nijika21.yourmoney.domain.backup.BackupMerchantCategoryRuleDto
import com.nijika21.yourmoney.domain.backup.BackupPayload
import com.nijika21.yourmoney.domain.backup.BackupReminderSettingsDto
import com.nijika21.yourmoney.domain.backup.BackupTransactionDto
import com.nijika21.yourmoney.domain.ledger.BalanceCalculator
import com.nijika21.yourmoney.domain.ledger.BudgetCalculator
import com.nijika21.yourmoney.domain.ledger.BudgetHealth
import com.nijika21.yourmoney.domain.ledger.CategoryAutoTagger
import com.nijika21.yourmoney.domain.ledger.MonthlySummaryCalculator
import com.nijika21.yourmoney.domain.ledger.PeriodTotals
import com.nijika21.yourmoney.domain.model.CategoryIds
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MerchantCategoryRule
import com.nijika21.yourmoney.domain.model.MonthlyBudget
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.Wallet
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.time.FixedTimeProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class Fase2FeaturesTest {

    private val time = FixedTimeProvider(Instant.parse("2026-12-20T05:00:00Z"))
    private val zone = ZoneId.of("Asia/Jakarta")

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
    fun `category auto tagger resolves built-in merchants, respects user rules, and ignores non-KELUAR`() {
        assertEquals(CategoryIds.MAKAN, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "GoFood Warteg", null, emptyList()))
        assertEquals(CategoryIds.BELANJA, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Indomaret Point", null, emptyList()))
        assertEquals(CategoryIds.TAGIHAN, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Token PLN", null, emptyList()))
        assertEquals(CategoryIds.LANGGANAN, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Spotify Premium", null, emptyList()))
        assertEquals(CategoryIds.TRANSPORT, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Parkir Motor", null, emptyList()))
        assertNull(CategoryAutoTagger.resolveCategory(Jenis.MASUK, "GoFood Refund", null, emptyList()))
        assertNull(CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Toko Excel", null, emptyList()))
        assertEquals(CategoryIds.TAGIHAN, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Pulsa XL 50k", null, emptyList()))

        val userRules = listOf(
            MerchantCategoryRule("r1", "kopi", CategoryIds.HIBURAN, false, 10L),
            MerchantCategoryRule("r2", "kopi kantor", CategoryIds.TAGIHAN, false, 5L),
        )
        assertEquals(CategoryIds.HIBURAN, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Kopi Kenangan", null, userRules))
        assertEquals(CategoryIds.TAGIHAN, CategoryAutoTagger.resolveCategory(Jenis.KELUAR, "Kopi Kantor Bulanan", null, userRules))
    }

    @Test
    fun `budget calculator computes safe to spend, caution, over, and excludes talangan`() {
        val ym = YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 20) // 12 days left inclusive (20..31)
        val now = time.nowMillis()
        val txs = listOf(
            Transaction("t1", Jenis.KELUAR, 400_000L, 0L, now, WalletIds.BCA, keterangan = "Makan", sumber = Sumber.MANUAL, categoryId = CategoryIds.MAKAN, createdAt = now),
            Transaction("t2", Jenis.KELUAR, 500_000L, 0L, now, WalletIds.BCA, keterangan = "Nalangin Budi", sumber = Sumber.MANUAL, talanganState = TalanganState.OPEN, createdAt = now),
        )
        val budgets = listOf(
            MonthlyBudget(MonthlyBudget.GLOBAL_ID, null, 1_600_000L, now),
            MonthlyBudget(MonthlyBudget.categoryBudgetId(CategoryIds.MAKAN), CategoryIds.MAKAN, 450_000L, now),
        )

        val summary = BudgetCalculator.calculate(ym, today, txs, budgets, recurringCommitments = 0L)
        assertEquals(400_000L, summary.spentMonth)
        assertEquals(1_200_000L, summary.remainingBudget)
        assertEquals(12, summary.remainingDays)
        assertEquals(100_000L, summary.safeToSpendPerDay)
        assertEquals(BudgetHealth.HEALTHY, summary.health)
        assertEquals(1, summary.categoryProgress.size)
        assertEquals(BudgetHealth.CAUTION, summary.categoryProgress.single().health)

        val lastDaySummary = BudgetCalculator.calculate(ym, LocalDate.of(2026, 12, 31), txs, budgets)
        assertEquals(1, lastDaySummary.remainingDays)
        assertEquals(1_200_000L, lastDaySummary.safeToSpendPerDay)

        val overBudgets = listOf(MonthlyBudget(MonthlyBudget.GLOBAL_ID, null, 300_000L, now))
        val over = BudgetCalculator.calculate(ym, today, txs, overBudgets)
        assertEquals(BudgetHealth.OVER, over.health)
        assertTrue((over.safeToSpendPerDay ?: 0L) < 0L)
    }

    @Test
    fun `period totals and monthly summary exclude talangan principal while wallet balance stays real`() {
        val ym = YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 20)
        val now = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val txs = listOf(
            Transaction("t1", Jenis.KELUAR, 100_000L, 0L, now, WalletIds.BCA, keterangan = "Makan", sumber = Sumber.MANUAL, categoryId = CategoryIds.MAKAN, createdAt = now),
            Transaction("t2", Jenis.KELUAR, 200_000L, 2_500L, now, WalletIds.BCA, keterangan = "Nalangin Andi", sumber = Sumber.MANUAL, talanganState = TalanganState.OPEN, createdAt = now),
            Transaction("t3", Jenis.KELUAR, 150_000L, 0L, now, WalletIds.BCA, keterangan = "Nalangin Siti", sumber = Sumber.MANUAL, talanganState = TalanganState.SETTLED, talanganRefId = "t4", createdAt = now),
            Transaction("t4", Jenis.MASUK, 150_000L, 0L, now, WalletIds.BCA, keterangan = "Bayar Siti", sumber = Sumber.MANUAL, talanganState = TalanganState.SETTLED, talanganRefId = "t3", createdAt = now),
            Transaction("t5", Jenis.MASUK, 1_000_000L, 0L, now, WalletIds.BCA, keterangan = "Gaji", sumber = Sumber.MANUAL, createdAt = now),
        )

        val totals = PeriodTotals.of(txs)
        assertEquals(1_000_000L, totals.masuk)
        assertEquals(102_500L, totals.keluar)

        // Real wallet balance still reflects actual money movement.
        val bca = Wallet(WalletIds.BCA, "BCA", WalletJenis.BANK, true, 0L, 0)
        val bcaBalance = BalanceCalculator.balanceOf(bca, txs)
        assertEquals(697_500L, bcaBalance)

        val summary = MonthlySummaryCalculator.calculate(ym, txs, 0L, zone, today)
        assertEquals(200_000L, summary.openTalanganTotal)
        assertEquals(1, summary.categoryBreakdown.size)
        assertEquals(CategoryIds.MAKAN, summary.categoryBreakdown.single().categoryId)
        assertEquals(100_000L, summary.categoryBreakdown.single().total)
        assertEquals(100, summary.categoryBreakdown.single().sharePercent)
    }

    @Test
    fun `talangan auto-offsets only unambiguous single match and unmark clears partner`() = runTest {
        val (repo, _, _) = ledger()
        repo.seedWalletsIfEmpty()

        val t1 = repo.catat(
            jenis = Jenis.KELUAR,
            nominal = 75_000L,
            walletId = WalletIds.BCA,
            keterangan = "Patungan Makan",
            waktu = time.nowMillis(),
            talanganState = TalanganState.OPEN,
        )
        val repay1 = repo.catat(
            jenis = Jenis.MASUK,
            nominal = 75_000L,
            walletId = WalletIds.GOPAY,
            keterangan = "Transfer Andi",
            waktu = time.nowMillis(),
        )
        assertTrue(repo.tryAutoOffsetTalangan(repay1))

        val t1After = repo.transaksi(t1.id)!!
        val repay1After = repo.transaksi(repay1.id)!!
        assertEquals(TalanganState.SETTLED, t1After.talanganState)
        assertEquals(TalanganState.SETTLED, repay1After.talanganState)
        assertEquals(repay1.id, t1After.talanganRefId)
        assertEquals(t1.id, repay1After.talanganRefId)

        // Unmarking clears partner row too.
        repo.setTalanganFlag(t1.id, false)
        assertNull(repo.transaksi(t1.id)!!.talanganState)
        assertNull(repo.transaksi(repay1.id)!!.talanganState)

        // Ambiguous two open talangans with same nominal must NOT auto-offset.
        repo.catat(
            jenis = Jenis.KELUAR,
            nominal = 50_000L,
            walletId = WalletIds.BCA,
            keterangan = "Talangan A",
            waktu = time.nowMillis(),
            talanganState = TalanganState.OPEN,
        )
        repo.catat(
            jenis = Jenis.KELUAR,
            nominal = 50_000L,
            walletId = WalletIds.BCA,
            keterangan = "Talangan B",
            waktu = time.nowMillis(),
            talanganState = TalanganState.OPEN,
        )
        val repayAmbig = repo.catat(
            jenis = Jenis.MASUK,
            nominal = 50_000L,
            walletId = WalletIds.BCA,
            keterangan = "Transfer Misteri",
            waktu = time.nowMillis(),
        )
        assertFalse(repo.tryAutoOffsetTalangan(repayAmbig))
        assertEquals(2, repo.observeOpenTalangan().first().size)

        // Settle with new income creates a linked MASUK transaction.
        val openOne = repo.observeOpenTalangan().first().first()
        assertTrue(repo.settleTalanganWithNewIncome(openOne.id, WalletIds.TUNAI))
        val settled = repo.transaksi(openOne.id)!!
        assertEquals(TalanganState.SETTLED, settled.talanganState)
        assertNotNull(settled.talanganRefId)
    }

    @Test
    fun `backup payload supports legacy v6 decoding and v7 round-trip`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyV6 = """
            {
              "formatVersion": 1,
              "schemaVersion": 6,
              "exportedAtMillis": 1700000000000,
              "wallets": [],
              "transactions": [],
              "dailyCashStatuses": [],
              "reconcileEvents": [],
              "monthlySummaries": [],
              "reminderSettings": {
                "hour": 20, "minute": 0, "vibrateMaxMinutes": 5, "repeatIntervalMinutes": 15,
                "snoozePresetsMinutes": [30,60,120], "blacklistedPackages": []
              }
            }
        """.trimIndent()
        val decodedLegacy = json.decodeFromString(BackupPayload.serializer(), legacyV6)
        assertTrue(decodedLegacy.categories.isEmpty())
        assertTrue(decodedLegacy.merchantCategoryRules.isEmpty())
        assertTrue(decodedLegacy.budgets.isEmpty())

        val v7 = BackupPayload(
            schemaVersion = 7,
            exportedAtMillis = time.nowMillis(),
            wallets = emptyList(),
            transactions = listOf(
                BackupTransactionDto(
                    id = "tx1",
                    jenis = "KELUAR",
                    nominal = 25_000L,
                    waktu = time.nowMillis(),
                    walletId = WalletIds.TUNAI,
                    keterangan = "Kopi",
                    sumber = "MANUAL",
                    createdAt = time.nowMillis(),
                    categoryId = CategoryIds.MAKAN,
                    talanganState = "OPEN",
                ),
            ),
            dailyCashStatuses = emptyList(),
            reconcileEvents = emptyList(),
            monthlySummaries = emptyList(),
            reminderSettings = BackupReminderSettingsDto(20, 0, 5, 15, listOf(30, 60, 120), emptyList(), true),
            categories = listOf(BackupCategoryDto(CategoryIds.MAKAN, "Makan", 0, true)),
            merchantCategoryRules = listOf(BackupMerchantCategoryRuleDto("r1", "kopi", CategoryIds.MAKAN, false, time.nowMillis())),
            budgets = listOf(BackupBudgetDto(MonthlyBudget.GLOBAL_ID, null, 2_000_000L, time.nowMillis())),
        )
        val encoded = json.encodeToString(v7)
        val roundTripped = json.decodeFromString(BackupPayload.serializer(), encoded)
        assertEquals(7, roundTripped.schemaVersion)
        assertEquals(CategoryIds.MAKAN, roundTripped.transactions.single().categoryId)
        assertEquals("OPEN", roundTripped.transactions.single().talanganState)
        assertEquals(1, roundTripped.categories.size)
        assertEquals(1, roundTripped.merchantCategoryRules.size)
        assertEquals(2_000_000L, roundTripped.budgets.single().limitAmount)
    }
}
