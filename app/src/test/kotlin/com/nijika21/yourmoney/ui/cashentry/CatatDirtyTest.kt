package com.nijika21.yourmoney.ui.cashentry

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What counts as work worth interrupting an exit for.
 *
 * The rule is content, not "differs from a blank form": jenis, wallet and the
 * date/time row all open on a sensible default, so a stray tap on Masuk must
 * not put a dialog between the user and the way out.
 */
class CatatDirtyTest {

    private val kosong = CatatUiState()

    @Test
    fun `a fresh form is clean`() {
        assertFalse(kosong.dirty)
    }

    @Test
    fun `a typed nominal is dirty`() {
        assertTrue(kosong.copy(nominalText = "5000").dirty)
    }

    @Test
    fun `a zero nominal is not - it is what an untouched field reads as`() {
        assertFalse(kosong.copy(nominalText = "0").dirty)
        assertFalse(kosong.copy(nominalText = "000").dirty)
        assertFalse(kosong.copy(nominalText = "").dirty)
    }

    @Test
    fun `keterangan alone is dirty`() {
        assertTrue(kosong.copy(keterangan = "kopi").dirty)
    }

    @Test
    fun `catatan alone is dirty`() {
        assertTrue(kosong.copy(catatan = "buat besok").dirty)
    }

    @Test
    fun `whitespace is not content`() {
        assertFalse(kosong.copy(keterangan = "   ").dirty)
        assertFalse(kosong.copy(catatan = "  ").dirty)
    }

    @Test
    fun `picking jenis, wallet or a time is not worth a prompt`() {
        assertFalse(kosong.copy(jenis = Jenis.MASUK).dirty)
        assertFalse(kosong.copy(walletId = WalletIds.BCA).dirty)
        assertFalse(kosong.copy(waktuMenit = 615).dirty)
        assertFalse(kosong.copy(tanggalEpochDay = 20_000L).dirty)
        assertFalse(
            kosong.copy(
                jenis = Jenis.PINDAH_DOMPET,
                walletId = WalletIds.BCA,
                walletTujuanId = WalletIds.GOPAY,
            ).dirty,
        )
    }

    @Test
    fun `dirty is not bisaSimpan - a half-filled form is exactly what needs protecting`() {
        // Nominal only: not saveable (no keterangan), but losing it would sting.
        val setengah = kosong.copy(nominalText = "25000", walletId = WalletIds.TUNAI)
        assertFalse(setengah.bisaSimpan)
        assertTrue(setengah.dirty)
    }
}
