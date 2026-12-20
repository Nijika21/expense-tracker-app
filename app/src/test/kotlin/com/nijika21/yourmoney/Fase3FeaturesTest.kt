package com.nijika21.yourmoney

import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.data.db.entity.toEntity
import com.nijika21.yourmoney.data.repository.FakeCustomParserRuleDao
import com.nijika21.yourmoney.data.repository.FakeRawNotificationDao
import com.nijika21.yourmoney.data.repository.FakeReconcileDao
import com.nijika21.yourmoney.data.repository.FakeRecurringBillDao
import com.nijika21.yourmoney.data.repository.FakeTransactionDao
import com.nijika21.yourmoney.data.repository.FakeWalletDao
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.data.repository.RecurringRepository
import com.nijika21.yourmoney.domain.backup.BackupPayload
import com.nijika21.yourmoney.domain.backup.BackupRecurringBillDto
import com.nijika21.yourmoney.domain.backup.BackupReminderSettingsDto
import com.nijika21.yourmoney.domain.backup.BackupTransactionDto
import com.nijika21.yourmoney.domain.backup.BackupWalletDto
import com.nijika21.yourmoney.domain.export.CsvExporter
import com.nijika21.yourmoney.domain.ledger.BalanceCalculator
import com.nijika21.yourmoney.domain.ledger.BudgetCalculator
import com.nijika21.yourmoney.domain.model.CategoryIds
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MonthlyBudget
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.RecurringBill
import com.nijika21.yourmoney.domain.model.RecurringSchedule
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.Wallet
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.domain.parser.BluParser
import com.nijika21.yourmoney.domain.parser.JagoParser
import com.nijika21.yourmoney.domain.parser.JeniusParser
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.parser.ParserRegistry
import com.nijika21.yourmoney.domain.parser.PayPalParser
import com.nijika21.yourmoney.domain.time.FixedTimeProvider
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

class Fase3FeaturesTest {

    private val time = FixedTimeProvider(Instant.parse("2026-12-20T05:00:00Z"))
    private val zone = ZoneId.of("Asia/Jakarta")

    private fun raw(pkg: String, id: String, title: String? = null, text: String? = null) = RawNotification(
        id = id,
        packageName = pkg,
        sbnKey = "0|$pkg|$id|null|1000",
        title = title,
        text = text,
        bigText = null,
        postTime = time.nowMillis(),
        receivedAt = time.nowMillis(),
        contentHash = "hash-$id",
        parseState = ParseState.BARU,
    )

    private fun rawEntity(pkg: String, id: String, title: String? = null, text: String? = null) =
        RawNotificationEntity(
            id = id,
            packageName = pkg,
            sbnKey = "0|$pkg|$id|null|1000",
            title = title,
            text = text,
            bigText = null,
            postTime = time.nowMillis(),
            receivedAt = time.nowMillis(),
            contentHash = "hash-$id",
            parseState = ParseState.BARU.name,
        )

    @Test
    fun `currency format converts, parses decimals, and preserves frozen rate snapshot`() {
        assertEquals(225_000L, CurrencyFormat.toIdr(1_250L, "USD", 18_000L))
        assertEquals(1_250L, CurrencyFormat.fromIdrToMinor(225_000L, "USD", 18_000L))
        assertEquals(1_250L, CurrencyFormat.parseDecimalInputToMinor("12.50", "USD"))
        assertEquals(1_250L, CurrencyFormat.parseDecimalInputToMinor("12,50", "USD"))
        assertEquals(123_450L, CurrencyFormat.parseDecimalInputToMinor("1,234.50", "USD"))
        assertEquals(123_450L, CurrencyFormat.parseDecimalInputToMinor("1.234,50", "USD"))
        assertEquals(1_500L, CurrencyFormat.parseDecimalInputToMinor("1,500", "JPY"))
        assertNull(CurrencyFormat.parseDecimalInputToMinor("abc", "USD"))
        assertEquals("$12.50", CurrencyFormat.formatMinor(1_250L, "USD"))
        assertEquals("${com.nijika21.yourmoney.domain.money.Rupiah.MINUS}$12.50", CurrencyFormat.formatMinor(-1_250L, "USD"))
        assertEquals("12.50", CurrencyFormat.formatMinorBare(1_250L, "USD", grouped = false))

        // Rate change updates live balance estimate without changing historical tx IDR nominal.
        val walletV1 = Wallet(
            id = WalletIds.PAYPAL,
            nama = "PayPal",
            jenis = WalletJenis.EWALLET,
            terhubung = true,
            saldoAwal = 10_000L, // $100.00
            urutan = 14,
            currencyCode = "USD",
            exchangeRateToIdr = 16_000L,
        )
        val tx = Transaction(
            id = "tx-usd-1",
            jenis = Jenis.KELUAR,
            nominal = 160_000L, // Frozen at Rp16.000/USD for $10.00
            waktu = time.nowMillis(),
            walletId = WalletIds.PAYPAL,
            keterangan = "Hosting",
            sumber = Sumber.MANUAL,
            originalAmount = 1_000L, // $10.00
            rateSnapshot = 16_000L,
            createdAt = time.nowMillis(),
        )
        val walletV2 = walletV1.copy(exchangeRateToIdr = 18_000L)
        assertEquals(9_000L, BalanceCalculator.nativeBalanceOf(walletV1, listOf(tx)))
        assertEquals(1_440_000L, BalanceCalculator.balanceOf(walletV1, listOf(tx))) // $90 * 16.000
        assertEquals(1_620_000L, BalanceCalculator.balanceOf(walletV2, listOf(tx))) // $90 * 18.000
        assertEquals(160_000L, tx.nominal) // Historical IDR amount stays frozen
    }

    @Test
    fun `paypal parser handles USD EUR IDR inflows outflows and drops promos or OTP`() {
        val parser = PayPalParser()

        val outUsd = parser.parse(
            raw("com.paypal.android.p2pmobile", "p1", "Payment sent", "You sent $12.50 to Spotify"),
        ) as ParseOutcome.Parsed
        assertEquals(WalletIds.PAYPAL, outUsd.tx.walletId)
        assertEquals(Jenis.KELUAR, outUsd.tx.jenis)
        assertEquals(1_250L, outUsd.tx.originalAmount)
        assertEquals("USD", outUsd.tx.currencyCode)
        assertEquals(CurrencyFormat.toIdr(1_250L, "USD", CurrencyFormat.defaultRateFor("USD")), outUsd.tx.nominal)

        val inEur = parser.parse(
            raw("com.paypal.android.p2pmobile", "p2", "Money received", "Alice sent you EUR 9.99"),
        ) as ParseOutcome.Parsed
        assertEquals(Jenis.MASUK, inEur.tx.jenis)
        assertEquals(999L, inEur.tx.originalAmount)
        assertEquals("EUR", inEur.tx.currencyCode)

        val outIdr = parser.parse(
            raw("com.paypal.android.p2pmobile", "p3", "Pembayaran", "Anda membayar Rp 50.000 ke Steam"),
        ) as ParseOutcome.Parsed
        assertEquals(Jenis.KELUAR, outIdr.tx.jenis)
        assertEquals(50_000L, outIdr.tx.nominal)
        assertNull(outIdr.tx.originalAmount)

        assertTrue(parser.parse(raw("com.paypal.android.p2pmobile", "p4", "Security", "Your OTP code is 123456")) is ParseOutcome.Ignored)
        assertTrue(parser.parse(raw("com.paypal.android.p2pmobile", "p5", "Special offer", "Earn cashback rewards $10.00 today!")) is ParseOutcome.Ignored)
    }

    @Test
    fun `csv exporter quotes RFC 4180 fields and neutralizes formula injection`() {
        assertEquals("\"'=SUM(A1:A2)\"", CsvExporter.sanitizeCell("=SUM(A1:A2)").let { if (it.startsWith("\"")) it else "\"$it\"" })
        assertTrue(CsvExporter.sanitizeCell("=CMD|' /C calc'!A0").startsWith("'="))
        assertTrue(CsvExporter.sanitizeCell("+1+1").startsWith("'+"))
        assertTrue(CsvExporter.sanitizeCell("-2+3").startsWith("'-"))
        assertTrue(CsvExporter.sanitizeCell("@SUM(1,1)").startsWith("\"'@"))
        assertEquals("'  =1+1", CsvExporter.sanitizeCell("  =1+1"))
        assertTrue(CsvExporter.sanitizeCell("\t=1+1").startsWith("'\t") || CsvExporter.sanitizeCell("\t=1+1").startsWith("\"'\t"))

        val tx = Transaction(
            id = "tx-csv",
            jenis = Jenis.KELUAR,
            nominal = 180_000L,
            biayaAdmin = 0L,
            waktu = time.nowMillis(),
            walletId = WalletIds.PAYPAL,
            keterangan = "=HYPERLINK(\"evil\")",
            catatan = "Baris 1,\n\"Kutip\"",
            sumber = Sumber.MANUAL,
            categoryId = CategoryIds.LANGGANAN,
            talanganState = TalanganState.OPEN,
            originalAmount = 1_000L,
            rateSnapshot = 18_000L,
            createdAt = time.nowMillis(),
        )
        val csv = CsvExporter.export(
            transactions = listOf(tx),
            walletNames = mapOf(WalletIds.PAYPAL to "PayPal"),
            walletCurrencies = mapOf(WalletIds.PAYPAL to "USD"),
            categoryNames = mapOf(CategoryIds.LANGGANAN to "Langganan"),
            zone = zone,
        )
        assertTrue(csv.startsWith(CsvExporter.HEADER + "\r\n"))
        assertTrue(csv.endsWith("\r\n"))
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"evil\"\")\""))
        assertTrue(csv.contains("\"Baris 1,\n\"\"Kutip\"\"\""))
        assertTrue(csv.contains(",180000,0,USD,10.00,18000,Manual,Belum lunas,"))
    }

    @Test
    fun `recurring schedule clamps due day, feeds safe to spend, and markPaid records expense once`() = runTest {
        val feb = YearMonth.of(2026, 2)
        val bill = RecurringBill("b1", "Wi-Fi", 300_000L, WalletIds.BCA, CategoryIds.TAGIHAN, dueDayOfMonth = 31, createdAt = 1L)
        assertEquals(LocalDate.of(2026, 2, 28), RecurringSchedule.effectiveDueDate(bill, feb))

        val dec = YearMonth.of(2026, 12)
        val dueToday = bill.copy(id = "b2", dueDayOfMonth = 20)
        val dueTomorrow = bill.copy(id = "b3", dueDayOfMonth = 21)
        val overdue = bill.copy(id = "b4", dueDayOfMonth = 15)
        val paid = bill.copy(id = "b5", dueDayOfMonth = 10, lastPaidYearMonth = "2026-12")
        val bills = listOf(dueToday, dueTomorrow, overdue, paid)
        val today = LocalDate.of(2026, 12, 20) // 12 days remaining inclusive

        assertEquals(900_000L, RecurringSchedule.unpaidCommitmentsForMonth(bills, dec))
        assertEquals(listOf("b2", "b3"), RecurringSchedule.dueSoonBills(bills, today).map { it.id })
        assertEquals(listOf("b4"), RecurringSchedule.overdueBills(bills, today).map { it.id })

        val budget = MonthlyBudget(MonthlyBudget.GLOBAL_ID, null, 2_100_000L, time.nowMillis())
        val summary = BudgetCalculator.calculate(
            yearMonth = dec,
            today = today,
            monthTransactions = emptyList(),
            budgets = listOf(budget),
            recurringCommitments = RecurringSchedule.unpaidCommitmentsForMonth(bills, dec),
        )
        // (2.100.000 - 900.000) / 12 = 100.000/hari
        assertEquals(100_000L, summary.safeToSpendPerDay)

        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val recurringDao = FakeRecurringBillDao()
        walletDao.insert(Wallet(WalletIds.BCA, "BCA", WalletJenis.BANK, true, 1_000_000L, 0).toEntity())
        val ledger = LedgerRepository(walletDao, txDao, FakeReconcileDao(), time, FakeCustomParserRuleDao())
        val recurringRepo = RecurringRepository(recurringDao, ledger, walletDao, time)

        val saved = recurringRepo.save(nama = "Spotify", nominal = 55_000L, walletId = WalletIds.BCA, categoryId = CategoryIds.LANGGANAN, dueDayOfMonth = 20)
        val firstPay = recurringRepo.markPaid(saved.id)
        val secondPay = recurringRepo.markPaid(saved.id)
        assertNotNull(firstPay)
        assertNull(secondPay)
        assertEquals(Jenis.KELUAR, firstPay!!.jenis)
        assertEquals(55_000L, firstPay.nominal)
        assertEquals(0L, RecurringSchedule.unpaidCommitmentsForMonth(recurringRepo.allOnce(), dec))
    }

    @Test
    fun `multi-kantong parsers never emit KELUAR and parsing repository routes to sub-wallets`() = runTest {
        val jagoMove = JagoParser().parse(
            raw("com.jago.digitalBanking", "j1", "Moved", "You moved Rp 100.000 from Main Pocket to Liburan"),
        ) as ParseOutcome.Parsed
        assertEquals(Jenis.PINDAH_DOMPET, jagoMove.tx.jenis)
        assertEquals("Main Pocket", jagoMove.tx.pocketMoveFrom)
        assertEquals("Liburan", jagoMove.tx.pocketMoveTo)

        val bluMove = BluParser().parse(
            raw("com.bcadigital.blu", "bl1", "bluSaving", "Top up bluSaving Liburan Rp 50.000 berhasil"),
        ) as ParseOutcome.Parsed
        assertEquals(Jenis.PINDAH_DOMPET, bluMove.tx.jenis)
        assertEquals("bluAccount", bluMove.tx.pocketMoveFrom)

        val jeniusMove = JeniusParser().parse(
            raw("com.btpn.dc", "jn1", "Flexi Saver", "You moved Rp 75.000 from Saldo Aktif to Flexi Saver"),
        ) as ParseOutcome.Parsed
        assertEquals(Jenis.PINDAH_DOMPET, jeniusMove.tx.jenis)
        assertEquals("Flexi Saver", jeniusMove.tx.pocketMoveTo)

        // Plain e-Card spend still parses as KELUAR.
        val jeniusSpend = JeniusParser().parse(
            raw("com.btpn.dc", "jn2", "Transaksi", "Payment Rp 40.000 at Starbucks using e-Card succeeded"),
        ) as ParseOutcome.Parsed
        assertEquals(Jenis.KELUAR, jeniusSpend.tx.jenis)

        // ParsingRepository ignores intra-pocket move when no child sub-wallet exists.
        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val rawDao = FakeRawNotificationDao()
        walletDao.insert(Wallet(WalletIds.JAGO, "Bank Jago", WalletJenis.BANK, true, 1_000_000L, 5).toEntity())
        val ledger = LedgerRepository(walletDao, txDao, FakeReconcileDao(), time, FakeCustomParserRuleDao())
        val parsing = ParsingRepository(rawDao, ledger, ParserRegistry(), time)

        rawDao.insert(rawEntity("com.jago.digitalBanking", "r-ignored", "Moved", "You moved Rp 100.000 from Main Pocket to Liburan"))
        val run1 = parsing.parsePending()
        assertEquals(1, run1.ignored)
        assertTrue(txDao.live().isEmpty())

        // Once sub-wallet "Liburan" exists, the move records as PINDAH_DOMPET without double counting.
        val sub = ledger.addSubWallet(WalletIds.JAGO, "Liburan")
        rawDao.insert(rawEntity("com.jago.digitalBanking", "r-move", "Moved", "You moved Rp 100.000 from Main Pocket to Liburan"))
        val run2 = parsing.parsePending()
        assertEquals(1, run2.parsed)
        val movedTx = txDao.live().single()
        assertEquals(Jenis.PINDAH_DOMPET.name, movedTx.jenis)
        assertEquals(WalletIds.JAGO, movedTx.walletId)
        assertEquals(sub.id, movedTx.walletTujuanId)

        val wallets = walletDao.all().map { it.toDomain() }
        val domainTxs = txDao.live().map {
            Transaction(it.id, Jenis.valueOf(it.jenis), it.nominal, it.biayaAdmin, it.waktu, it.walletId, it.walletTujuanId, it.keterangan, sumber = Sumber.valueOf(it.sumber), createdAt = it.createdAt)
        }
        assertEquals(1_000_000L, BalanceCalculator.totalBalance(wallets, domainTxs))
    }

    @Test
    fun `backup v8 round-trips FX sub-wallets and recurring bills while decoding legacy v7`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val v8Payload = BackupPayload(
            schemaVersion = 8,
            exportedAtMillis = time.nowMillis(),
            wallets = listOf(
                BackupWalletDto(WalletIds.JAGO, "Bank Jago", "BANK", true, 500_000L, 5),
                BackupWalletDto("sub_1", "Liburan", "BANK", true, 0L, 15, parentWalletId = WalletIds.JAGO),
                BackupWalletDto(WalletIds.PAYPAL, "PayPal", "EWALLET", true, 10_000L, 14, currencyCode = "USD", exchangeRateToIdr = 18_000L),
            ),
            transactions = listOf(
                BackupTransactionDto(
                    id = "tx-fx",
                    jenis = "KELUAR",
                    nominal = 180_000L,
                    waktu = time.nowMillis(),
                    walletId = WalletIds.PAYPAL,
                    keterangan = "Domain",
                    sumber = "MANUAL",
                    originalAmount = 1_000L,
                    rateSnapshot = 18_000L,
                    createdAt = time.nowMillis(),
                ),
            ),
            dailyCashStatuses = emptyList(),
            reconcileEvents = emptyList(),
            monthlySummaries = emptyList(),
            reminderSettings = BackupReminderSettingsDto(21, 0, 10, 30, listOf(15, 30), emptyList()),
            recurringBills = listOf(
                BackupRecurringBillDto("b1", "Wi-Fi", 300_000L, WalletIds.JAGO, CategoryIds.TAGIHAN, 25, true, "2026-12", true, time.nowMillis()),
            ),
        )
        val decodedV8 = json.decodeFromString<BackupPayload>(json.encodeToString(v8Payload))
        assertEquals(8, decodedV8.schemaVersion)
        assertEquals("USD", decodedV8.wallets.last().currencyCode)
        assertEquals(18_000L, decodedV8.wallets.last().exchangeRateToIdr)
        assertEquals(WalletIds.JAGO, decodedV8.wallets[1].parentWalletId)
        assertEquals(1_000L, decodedV8.transactions.single().originalAmount)
        assertEquals(18_000L, decodedV8.transactions.single().rateSnapshot)
        assertEquals(1, decodedV8.recurringBills.size)

        val legacyV7Json = """
            {"formatVersion":1,"schemaVersion":7,"exportedAtMillis":1700000000000,
             "wallets":[{"id":"tunai","nama":"Tunai","jenis":"CASH","terhubung":false,"saldoAwal":0,"urutan":99,"aktif":true}],
             "transactions":[],"dailyCashStatuses":[],"reconcileEvents":[],"monthlySummaries":[],
             "reminderSettings":{"hour":21,"minute":0,"vibrateMaxMinutes":10,"repeatIntervalMinutes":30,"snoozePresetsMinutes":[15],"blacklistedPackages":[],"enabled":true}}
        """.trimIndent()
        val decodedLegacy = json.decodeFromString<BackupPayload>(legacyV7Json)
        assertEquals("IDR", decodedLegacy.wallets.single().currencyCode)
        assertEquals(1L, decodedLegacy.wallets.single().exchangeRateToIdr)
        assertNull(decodedLegacy.wallets.single().parentWalletId)
        assertTrue(decodedLegacy.recurringBills.isEmpty())
    }
}
