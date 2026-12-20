package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.PayloadRedactor
import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletCatalog
import com.nijika21.yourmoney.domain.model.WalletIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationEngineV2Test {

    private val registry = ParserRegistry(
        listOf(
            BcaParser(),
            GopayParser(),
            OvoParser(),
            ShopeepayParser(),
            DanaParser(),
            JagoParser(),
            LivinParser(),
            BrimoParser(),
            WondrBniParser(),
            SeaBankParser(),
            BluParser(),
            JeniusParser(),
            BsiParser(),
            LinkAjaParser(),
            PayPalParser(),
        ),
    )

    private fun raw(pkg: String, title: String? = null, text: String? = null, bigText: String? = null) =
        RawNotification(
            id = "raw-1",
            packageName = pkg,
            sbnKey = "0|$pkg|1|null|1000",
            title = title,
            text = text,
            bigText = bigText,
            postTime = 1_700_000_000_000L,
            receivedAt = 1_700_000_001_000L,
            contentHash = "hash",
            parseState = ParseState.BARU,
        )

    @Test
    fun `sensitive guard drops OTP, PIN, and login alerts`() {
        assertTrue(SensitiveContentGuard.isSensitive("Kode OTP", "Jangan bagikan kode OTP 482910 ke siapapun", null))
        assertTrue(SensitiveContentGuard.isSensitive("Verifikasi", "Kode verifikasi login Anda: 123456", null))
        assertTrue(SensitiveContentGuard.isSensitive("m-BCA", "Masukkan PIN untuk melanjutkan", null))
        assertFalse(SensitiveContentGuard.isSensitive("Pembayaran berhasil", "Pembayaran Rp 25.000 di Kopi Kenangan berhasil", null))
    }

    @Test
    fun `failed attempt veto catches declined transactions`() {
        assertTrue(SensitiveContentGuard.isFailedAttempt("Transaksi gagal", "Saldo tidak cukup untuk transaksi Rp 50.000", null))
        assertTrue(SensitiveContentGuard.isFailedAttempt("Payment failed", "Transaction declined", null))
        assertFalse(SensitiveContentGuard.isFailedAttempt("Pembayaran berhasil", "Rp 15.000 di Indomaret", null))
    }

    @Test
    fun `myBCA English and Indonesian notifications parse cleanly`() {
        val en = raw(
            pkg = "com.bca.mybca.omni.android",
            title = "myBCA",
            text = "You spent IDR 45,000.00 at KOPI KENANGAN.",
        )
        val outEn = registry.parse(en).outcome as ParseOutcome.Parsed
        assertEquals(WalletIds.BCA, outEn.tx.walletId)
        assertEquals(Jenis.KELUAR, outEn.tx.jenis)
        assertEquals(45_000L, outEn.tx.nominal)

        val id = raw(
            pkg = "com.bca.mybca.omni.android",
            title = "myBCA",
            text = "Anda menerima Rp 250.000 dari BUDI SANTOSO di kategori Transfer.",
        )
        val outId = registry.parse(id).outcome as ParseOutcome.Parsed
        assertEquals(WalletIds.BCA, outId.tx.walletId)
        assertEquals(Jenis.MASUK, outId.tx.jenis)
        assertEquals(250_000L, outId.tx.nominal)
    }

    @Test
    fun `Gojek app and incoming GoPay notifications parse cleanly`() {
        val gojek = raw(
            pkg = "com.gojek.app",
            title = "GoPay",
            text = "Kamu baru saja terima Rp 100.000 dari Andi",
        )
        val out = registry.parse(gojek).outcome as ParseOutcome.Parsed
        assertEquals(WalletIds.GOPAY, out.tx.walletId)
        assertEquals(Jenis.MASUK, out.tx.jenis)
        assertEquals(100_000L, out.tx.nominal)
    }

    @Test
    fun `ShopeePay parses outflow and extracts reportedBalance`() {
        val spay = raw(
            pkg = "com.shopeepay.id",
            title = "Pembayaran Berhasil",
            text = "Pembayaran Rp32.500 di Alfamart berhasil. Sisa saldo Rp167.500",
        )
        val out = registry.parse(spay).outcome as ParseOutcome.Parsed
        assertEquals(WalletIds.SHOPEEPAY, out.tx.walletId)
        assertEquals(Jenis.KELUAR, out.tx.jenis)
        assertEquals(32_500L, out.tx.nominal)
        assertEquals(167_500L, out.tx.reportedBalance)
    }

    @Test
    fun `DANA ignores promos and parses transfers`() {
        val promo = raw("id.dana", "A+ Rewards", "Misi selesai! Klaim hadiah bonus beans sekarang!")
        assertTrue(registry.parse(promo).outcome is ParseOutcome.Ignored)

        val tx = raw("id.dana", "Pembayaran Berhasil", "Pembayaran Rp25.000 ke Indomaret berhasil")
        val out = registry.parse(tx).outcome as ParseOutcome.Parsed
        assertEquals(WalletIds.DANA, out.tx.walletId)
        assertEquals(Jenis.KELUAR, out.tx.jenis)
        assertEquals(25_000L, out.tx.nominal)
    }

    @Test
    fun `Bank Jago parses Main Pocket and ignores Sub-Pocket and GoPay Tabungan`() {
        val main = raw("com.jago.digitalBanking", "Payment Successful", "You've paid Rp 42.000 to Fore Coffee")
        val out = registry.parse(main).outcome as ParseOutcome.Parsed
        assertEquals(WalletIds.JAGO, out.tx.walletId)
        assertEquals(Jenis.KELUAR, out.tx.jenis)
        assertEquals(42_000L, out.tx.nominal)

        val gopayTabungan = raw("com.jago.digitalBanking", "GoPay Tabungan", "You've paid Rp 20.000 with GoPay Tabungan")
        assertTrue(registry.parse(gopayTabungan).outcome is ParseOutcome.Ignored)

        val subPocket = raw("com.jago.digitalBanking", "Kantong Liburan", "Rp 50.000 has been moved from Kantong Tabungan to Kantong Liburan.")
        val outSubPocket = registry.parse(subPocket).outcome as ParseOutcome.Parsed
        assertEquals(Jenis.PINDAH_DOMPET, outSubPocket.tx.jenis)
        assertEquals("Kantong Tabungan", outSubPocket.tx.pocketMoveFrom)
        assertEquals("Kantong Liburan", outSubPocket.tx.pocketMoveTo)

        val idIn = raw("com.jago.digitalBanking", "Uang masuk", "Budi telah mengirim Rp50.000 ke kamu")
        val outIdIn = registry.parse(idIn).outcome as ParseOutcome.Parsed
        assertEquals(Jenis.MASUK, outIdIn.tx.jenis)
        assertEquals(50_000L, outIdIn.tx.nominal)
        assertEquals("Budi", outIdIn.tx.keterangan)
    }

    @Test
    fun `community bank parsers ignore promotional notifications`() {
        val promo = raw("id.bmri.livin", "Promo Livin", "Promo cashback Rp50.000 untuk pembayaran QRIS!")
        assertTrue(registry.parse(promo).outcome is ParseOutcome.Ignored)
    }

    @Test
    fun `template engine rejects ReDoS-prone adjacent or excessive ABAIKAN`() {
        assertNotNull(NotificationTemplateEngine.validate("Bayar {ABAIKAN} {ABAIKAN} {NOMINAL}"))
        assertNotNull(
            NotificationTemplateEngine.validate(
                "A {ABAIKAN} B {ABAIKAN} C {ABAIKAN} D {ABAIKAN} E {ABAIKAN} F {ABAIKAN} G {ABAIKAN} {NOMINAL}",
            ),
        )
    }

    @Test
    fun `all 8 community Indonesian bank and e-wallet parsers parse sample transactions`() {
        val samples = listOf(
            Triple("id.bmri.livin", "Transaksi QRIS berhasil sebesar Rp 35.000 di Kopi Kenangan", WalletIds.LIVIN),
            Triple("id.co.bri.brimo", "Pembayaran QRIS Rp 22.000 di Warung Mba Yanti berhasil", WalletIds.BRIMO),
            Triple("id.bni.wondr", "Pembayaran Rp 55.000 di Solaria berhasil", WalletIds.WONDR),
            Triple("id.co.seabank.android", "Transfer masuk Rp 500.000 dari REZA berhasil", WalletIds.SEABANK),
            Triple("com.bcadigital.blu", "Transaksi keluar Rp 18.000 di FamilyMart berhasil", WalletIds.BLU),
            Triple("com.btpn.dc", "Payment Rp 75.000 at Starbucks succeeded", WalletIds.JENIUS),
            Triple("co.id.bankbsi.superapp", "Pembayaran QRIS Rp 29.000 di Mixue berhasil", WalletIds.BSI),
            Triple("com.telkom.mwallet", "Pembayaran Rp 15.000 di MRT Jakarta berhasil", WalletIds.LINKAJA),
        )
        for ((pkg, body, expectedWallet) in samples) {
            val out = registry.parse(raw(pkg, "Transaksi", body)).outcome
            assertTrue("Expected Parsed for $pkg, got $out", out is ParseOutcome.Parsed)
            assertEquals(expectedWallet, (out as ParseOutcome.Parsed).tx.walletId)
        }
        assertEquals(15, WalletCatalog.presets.size)
    }

    @Test
    fun `template engine synthesizes, validates, and matches safely without raw regex`() {
        val sampleBody = "Pembayaran Rp 45.000 di Kopi Kenangan telah berhasil."
        val tpl = NotificationTemplateEngine.synthesizeFromSample(sampleBody, "Kopi Kenangan")
        assertNotNull(tpl)
        assertNull(NotificationTemplateEngine.validate(tpl!!))

        val rule = CustomParserRule(
            id = "r1",
            walletId = "custom_1",
            packageName = "id.bank.custom",
            titleContains = null,
            templatePattern = tpl,
            action = CustomRuleAction.KELUAR,
            createdAt = 1L,
        )
        val nextRaw = raw("id.bank.custom", null, "Pembayaran Rp 82.500 di Bakmi GM telah berhasil.")
        val out = NotificationTemplateEngine.match(nextRaw, listOf(rule)) as ParseOutcome.Parsed
        assertEquals("custom_1", out.tx.walletId)
        assertEquals(82_500L, out.tx.nominal)
        assertEquals("Bakmi GM", out.tx.keterangan)
    }

    @Test
    fun `payload redactor masks PII before sharing`() {
        val sample = raw(
            pkg = "com.bca",
            title = "Transfer dari user@example.com",
            text = "Rekening 123456789012 transfer Rp 50.000 ke +6281234567890 OTP 987654",
        )
        val redacted = PayloadRedactor.formatRedactedSample(sample)
        assertFalse(redacted.contains("user@example.com"))
        assertFalse(redacted.contains("123456789012"))
        assertFalse(redacted.contains("081234567890"))
        assertFalse(redacted.contains("987654"))
        assertTrue(redacted.contains("<EMAIL>"))
        assertTrue(redacted.contains("<PHONE>"))
        assertTrue(redacted.contains("<OTP>"))
    }
}
