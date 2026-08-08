package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How the parsers behave when a bank rewrites its copy.
 *
 * **These are not corpus fixtures.** The corpus rule is "captured, never
 * invented", and every string here is invented on purpose — that is the point.
 * `ParserCorpusTest` proves the parsers read the wordings we have actually seen;
 * this file probes what happens to the wordings we have not, because a bank
 * changing a sentence is the single most likely future cause of a wrong number.
 *
 * The bar throughout: a rewrite may cost us the row (it lands in UNRECOGNIZED,
 * where a human sees it), but it must never produce a **wrong** row.
 */
class ParserRobustnessTest {

    private val bca = BcaParser()

    @Test
    fun `a promotional sentence after the category cannot turn a purchase into cash`() {
        // The old category pattern ran to the end of the body, so it captured
        // "Belanja. Butuh uang tunai? Tarik di ATM" — which contains "tunai", and
        // the cash branch then booked an ordinary card purchase as a transfer to
        // the Tunai wallet. Cash balance up Rp10.000, spending down Rp10.000,
        // nothing on any screen to explain either.
        val outcome = bca.parse(
            raw("Financial Diary: Pengeluaran sebesar IDR 10,000.00 di kategori Belanja. Butuh uang tunai? Tarik di ATM."),
        )

        val tx = (outcome as ParseOutcome.Parsed).tx
        assertEquals(Jenis.KELUAR, tx.jenis)
        assertEquals(10_000L, tx.nominal)
        assertEquals(WalletIds.BCA, tx.walletId)
        assertEquals("Belanja", tx.keterangan)
    }

    @Test
    fun `a second line does not hide the category`() {
        // `$` is not MULTILINE and `.` does not cross a newline, so any body with
        // a trailing line used to yield no category at all — which dropped
        // confirmed cash rows into UNRECOGNIZED.
        val outcome = bca.parse(
            raw("Financial Diary: Pemasukan sebesar IDR 150,000.00 di kategori Setoran Tunai.\nSaldo: Rp1.000.000"),
        )

        val tx = (outcome as ParseOutcome.Parsed).tx
        assertEquals("still the same deposit, described twice", Jenis.PINDAH_DOMPET, tx.jenis)
        assertEquals(WalletIds.TUNAI, tx.walletId)
        assertEquals(WalletIds.BCA, tx.walletTujuanId)
        assertEquals(150_000L, tx.nominal)
    }

    @Test
    fun `a full stop after the amount does not stop the notification parsing`() {
        // `[\d.,]+` swallowed the sentence's period, AmountNormalizer then
        // declined the token, and the whole notification fell out as NotMine. One
        // added full stop in BCA's copy would have silenced every BCA row.
        val outcome = bca.parse(
            raw("Dana masuk melalui layanan BI-Fast sebesar Rp 10,000.00."),
        )

        val tx = (outcome as ParseOutcome.Parsed).tx
        assertEquals(Jenis.MASUK, tx.jenis)
        assertEquals(10_000L, tx.nominal)
    }

    @Test
    fun `the receipt is found whether it sits in text or in bigText`() {
        // BigTextStyle does not guarantee bigText contains text. Reading only
        // bigText would have lost this row entirely.
        val outcome = bca.parse(
            RawNotification(
                id = "r",
                packageName = "com.bca",
                sbnKey = "k",
                title = "BCA mobile",
                text = "Berhasil - Tarik Tunai 100,000",
                bigText = "Cek mutasi Anda di aplikasi.",
                postTime = 0L,
                contentHash = "h",
                parseState = com.nijika21.yourmoney.domain.model.ParseState.BARU,
                parserId = null,
                receivedAt = 0L,
            ),
        )

        val tx = (outcome as ParseOutcome.Parsed).tx
        assertEquals(Jenis.PINDAH_DOMPET, tx.jenis)
        assertEquals(WalletIds.BCA, tx.walletId)
        assertEquals(WalletIds.TUNAI, tx.walletTujuanId)
        assertEquals(100_000L, tx.nominal)
    }

    @Test
    fun `a three-decimal rewrite is declined rather than booked a thousand times over`() {
        // The end-to-end version of AmountNormalizer's mixed-separator guard.
        // Losing the row is acceptable; booking Rp10.000.000 for Rp10.000 is not.
        val outcome = bca.parse(
            raw("Financial Diary: Pemasukan sebesar IDR 10,000.000 di kategori Transfer Rekening."),
        )

        assertTrue("a shape we cannot read must stay visible, not guess", outcome is ParseOutcome.NotMine)
    }

    private fun raw(body: String) = RawNotification(
        id = "r",
        packageName = "com.bca",
        sbnKey = "k",
        title = "BCA mobile",
        text = body,
        bigText = body,
        postTime = 0L,
        contentHash = "h",
        parseState = com.nijika21.yourmoney.domain.model.ParseState.BARU,
        parserId = null,
        receivedAt = 0L,
    )
}
