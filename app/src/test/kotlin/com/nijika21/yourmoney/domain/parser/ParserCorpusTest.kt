package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parser corpus — TDD §11 calls this the highest-value suite in the project.
 *
 * Every fixture under `src/test/resources/notifications/` is run through the real
 * registry and checked against the `expectedParse` recorded in the file itself.
 * A new bank wording is therefore a new JSON file and never a change here, which
 * is what keeps the suite maintainable as the corpus grows.
 */
class ParserCorpusTest {

    private val registry = ParserRegistry()

    @Test
    fun `every fixture parses to the outcome recorded in its own file`() {
        val checked = mutableListOf<String>()

        for ((name, fixture) in NotificationCorpus.all()) {
            val expected = fixture.expectedParse ?: continue
            checked += name

            val attempt = registry.parse(fixture.toRaw())

            when (expected.outcome) {
                ExpectedParse.Outcome.NOT_MINE ->
                    assertTrue(
                        "$name: expected no parser to claim it, got ${attempt.outcome}",
                        attempt.outcome is ParseOutcome.NotMine,
                    )

                ExpectedParse.Outcome.IGNORED ->
                    assertTrue(
                        "$name: expected Ignored, got ${attempt.outcome}",
                        attempt.outcome is ParseOutcome.Ignored,
                    )

                ExpectedParse.Outcome.PARSED -> {
                    val outcome = attempt.outcome
                    assertTrue(
                        "$name: expected Parsed, got $outcome",
                        outcome is ParseOutcome.Parsed,
                    )
                    val tx = (outcome as ParseOutcome.Parsed).tx
                    expected.jenis?.let { assertEquals("$name jenis", it, tx.jenis.name) }
                    expected.nominal?.let { assertEquals("$name nominal", it, tx.nominal) }
                    expected.walletId?.let { assertEquals("$name walletId", it, tx.walletId) }
                    assertEquals("$name walletTujuanId", expected.walletTujuanId, tx.walletTujuanId)
                    expected.keterangan?.let {
                        assertEquals("$name keterangan", it, tx.keterangan)
                    }
                    expected.transferCandidate?.let {
                        assertEquals("$name transferCandidate", it, tx.transferCandidate)
                    }
                    expected.parserId?.let {
                        assertEquals("$name parserId", it, attempt.parser?.id)
                    }
                }
            }
        }

        // Guards the loader itself: a broken resource path would silently turn
        // this whole suite into a no-op that passes.
        assertTrue("no fixtures were checked — is the corpus on the classpath?", checked.size >= 8)
    }

    @Test
    fun `the promo that arrived 88ms before a real receipt is not money`() {
        // The negative fixture that matters most: same package, same channel, a
        // number right next to a currency-shaped word. Anything that reads "26
        // GoPay Coins" as an amount books income that never existed.
        val promo = NotificationCorpus.named("gopay/2026-08-06-promo-coins.json")
        assertTrue(registry.parse(promo.toRaw()).outcome is ParseOutcome.NotMine)
    }

    @Test
    fun `an ATM operation's two notifications produce identical rows`() {
        // BCA sends both for one deposit. If they disagree in any field the
        // deduplicator will not collapse them and the 150.000 is booked twice.
        val berhasil = parsedOf("bca/2026-08-08-setor-tunai-berhasil.json")
        val diary = parsedOf("bca/2026-08-08-setor-tunai-financial-diary.json")

        assertEquals(berhasil.jenis, diary.jenis)
        assertEquals(berhasil.nominal, diary.nominal)
        assertEquals(berhasil.walletId, diary.walletId)
        assertEquals(berhasil.walletTujuanId, diary.walletTujuanId)
        assertEquals(berhasil.keterangan, diary.keterangan)
    }

    @Test
    fun `cash movements never enter the transfer matcher`() {
        // Cash has no app, so the other side can never notify. A candidate that
        // is structurally unpairable would sit PENDING, time out, and then be
        // raised as an unmatched transfer about nothing.
        for (name in listOf(
            "bca/2026-08-08-setor-tunai-berhasil.json",
            "bca/2026-08-08-setor-tunai-financial-diary.json",
            "bca/2026-08-08-tarik-tunai-berhasil.json",
            "bca/2026-08-08-tarik-tunai-financial-diary.json",
        )) {
            val tx = parsedOf(name)
            assertEquals("$name should resolve both sides itself", Jenis.PINDAH_DOMPET, tx.jenis)
            assertTrue("$name must not be a matcher candidate", !tx.transferCandidate)
            assertNotNull("$name needs a destination wallet", tx.walletTujuanId)
        }
    }

    @Test
    fun `a merchant payment is never a transfer candidate`() {
        // A shop is not one of this user's wallets. Offering it to the matcher
        // would let two unrelated purchases of the same size become a transfer.
        val merchant = parsedOf("gopay/2026-08-06-pembayaran-merchant.json")
        assertTrue(!merchant.transferCandidate)
    }

    @Test
    fun `a purchase with no counterparty is still a transaction`() {
        // Regression guard for a bug the device found: requiring a counterparty
        // dropped every card purchase into UNRECOGNIZED, which is a real expense
        // silently absent from the ledger.
        val belanja = parsedOf("bca/2026-08-07-belanja-tanpa-lawan.json")
        assertEquals(Jenis.KELUAR, belanja.jenis)
        assertEquals(10_000L, belanja.nominal)
        assertEquals("the category is the only label available", "Belanja", belanja.keterangan)
    }

    @Test
    fun `a counterparty-less outflow is still offered to the matcher`() {
        // Two rows with identical structure — no `dari`/`ke`, just a category —
        // and only one is a retail purchase. The other is the BCA half of an OVO
        // topup whose counterpart lands 886ms later. Nothing in the text tells
        // them apart, so both stay candidates and the matcher decides. Excluding
        // them left a phantom expense and a phantom income in the day's figures.
        for (name in listOf(
            "bca/2026-08-07-belanja-tanpa-lawan.json",
            "bca/2026-08-08-pengeluaran-topup-ovo.json",
        )) {
            assertTrue("$name must stay a candidate", parsedOf(name).transferCandidate)
        }
    }

    @Test
    fun `the OVO topup pair is two halves of the same amount`() {
        val bankOut = parsedOf("bca/2026-08-08-pengeluaran-topup-ovo.json")
        val walletIn = parsedOf("ovo/2026-08-08-topup.json")

        assertEquals(Jenis.KELUAR, bankOut.jenis)
        assertEquals(Jenis.MASUK, walletIn.jenis)
        assertEquals("the fee is charged separately, so both sides match exactly",
            bankOut.nominal, walletIn.nominal)
        assertTrue(bankOut.walletId != walletIn.walletId)
        assertTrue(bankOut.transferCandidate && walletIn.transferCandidate)
        assertTrue("886ms apart on the device", bankOut.waktu - walletIn.waktu in 1..2_000)
    }

    @Test
    fun `an announced fee is an ordinary outflow, not a matcher candidate`() {
        // OVO charges its fee in a separate notification rather than shorting the
        // transfer, so §3.5's computed-fee path never fires for it.
        val fee = parsedOf("ovo/2026-08-08-biaya-topup.json")
        assertEquals(Jenis.KELUAR, fee.jenis)
        assertEquals(1_000L, fee.nominal)
        assertEquals(WalletIds.OVO, fee.walletId)
        assertTrue(!fee.transferCandidate)
    }

    @Test
    fun `the fee wording is never mistaken for the topup it names`() {
        // Both strings contain "top up". Reading the fee as a credit would book
        // a Rp1.000 charge as Rp1.000 of income.
        val fee = parsedOf("ovo/2026-08-08-biaya-topup.json")
        assertEquals(Jenis.KELUAR, fee.jenis)
        assertEquals(Jenis.MASUK, parsedOf("ovo/2026-08-08-topup.json").jenis)
    }

    @Test
    fun `one incoming BI-Fast transfer produces two identical rows`() {
        // Third double-notification shape in the corpus. They must agree or the
        // deduplicator will not collapse them and the money is counted twice.
        val diary = parsedOf("bca/2026-08-08-pemasukan-bifast-diary.json")
        val biFast = parsedOf("bca/2026-08-08-bifast-masuk.json")

        assertEquals(diary.jenis, biFast.jenis)
        assertEquals(diary.nominal, biFast.nominal)
        assertEquals(diary.walletId, biFast.walletId)
        assertEquals(diary.walletTujuanId, biFast.walletTujuanId)
        assertTrue("the diary copy arrives first and keeps the sender's name",
            diary.waktu < biFast.waktu)
    }

    @Test
    fun `the withdrawal category is read by keyword, not by its exact text`() {
        // It turned out to be "Uang Tunai", not the "Tarik Tunai" anyone would
        // have hardcoded. Matching the word alone is what made that survivable.
        val tarik = parsedOf("bca/2026-08-08-tarik-tunai-financial-diary.json")
        assertEquals(Jenis.PINDAH_DOMPET, tarik.jenis)
        assertEquals(WalletIds.BCA, tarik.walletId)
        assertEquals(WalletIds.TUNAI, tarik.walletTujuanId)
    }

    @Test
    fun `bank masks are never assumed to have a fixed shape`() {
        // Two real masks, three months apart, hide different numbers of leading
        // characters per word.
        assertEquals(
            "***PET **AK ***GSA",
            parsedOf("bca/2026-08-06-pemasukan-transfer.json").keterangan,
        )
        assertEquals(
            "**TRA **UNG ***KTR",
            parsedOf("bca/2026-08-08-pemasukan-transfer-mask.json").keterangan,
        )
    }

    @Test
    fun `the live transfer pair is two halves of the same amount`() {
        // §3.5's first real fixture: 2.639 seconds apart on the actual device.
        val out = parsedOf("gopay/2026-08-06-transfer-keluar.json")
        val into = parsedOf("bca/2026-08-06-pemasukan-transfer.json")

        assertEquals(Jenis.KELUAR, out.jenis)
        assertEquals(Jenis.MASUK, into.jenis)
        assertEquals(out.nominal, into.nominal)
        assertTrue(out.walletId != into.walletId)
        assertTrue("both halves have to be offered to the matcher", out.transferCandidate)
        assertTrue("both halves have to be offered to the matcher", into.transferCandidate)

        val gap = into.waktu - out.waktu
        assertTrue("the window has to survive the real 2.6s gap", gap in 1..3_000)
    }

    @Test
    fun `no parser claims a package it did not declare`() {
        // The privacy boundary's sibling: a parser reaching outside its packages
        // would read another app's notifications by accident.
        for (parser in ParserRegistry.defaultParsers) {
            for ((name, fixture) in NotificationCorpus.all()) {
                if (fixture.packageName in parser.packages) continue
                assertTrue(
                    "${parser.id} claimed $name from ${fixture.packageName}",
                    parser.parse(fixture.toRaw()) is ParseOutcome.NotMine,
                )
            }
        }
    }

    @Test
    fun `parser ids are unique and versioned`() {
        val ids = ParserRegistry.defaultParsers.map { it.id }
        assertEquals("parser ids must be unique — provenance depends on it", ids.size, ids.toSet().size)
        assertTrue(ParserRegistry.defaultParsers.all { it.version >= 1 })
        assertTrue(ParserRegistry.defaultParsers.all { it.packages.isNotEmpty() })
    }

    private fun parsedOf(name: String): ParsedTransaction {
        val outcome = registry.parse(NotificationCorpus.named(name).toRaw()).outcome
        assertTrue("$name did not parse: $outcome", outcome is ParseOutcome.Parsed)
        return (outcome as ParseOutcome.Parsed).tx
    }
}
