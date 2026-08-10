package com.nijika21.yourmoney.ui.detail

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** §8.4 dirty morph — whether the edit sheet has anything worth saving. */
class EditsDirtyTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 9, 15)

    private fun millis(date: LocalDate, h: Int = 0, m: Int = 0): Long =
        date.atTime(LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    private fun tx(
        waktu: Long = millis(today, 9, 0),
        walletId: String = "TUNAI",
        catatan: String? = null,
        tanggalTransaksi: Long? = null,
    ) = Transaction(
        id = "tx1",
        jenis = Jenis.KELUAR,
        nominal = 10_000,
        waktu = waktu,
        walletId = walletId,
        keterangan = "Indomaret",
        catatan = catatan,
        sumber = Sumber.MANUAL,
        tanggalTransaksi = tanggalTransaksi,
        createdAt = millis(today),
    )

    @Test
    fun `untouched drafts never read as dirty`() {
        assertFalse(editsDirty(Edits(), tx(), zone))
    }

    @Test
    fun `same wallet, date and minute is clean`() {
        val edits = Edits(
            wallet = "TUNAI",
            epochDay = today.toEpochDay(),
            menit = 9 * 60,
            catatan = "",
        )
        assertFalse(editsDirty(edits, tx(), zone))
    }

    @Test
    fun `a different wallet dirty the sheet`() {
        assertTrue(editsDirty(Edits(wallet = "BCA"), tx(), zone))
    }

    @Test
    fun `a different date dirty the sheet`() {
        val edits = Edits(epochDay = today.minusDays(1).toEpochDay(), menit = 9 * 60)
        assertTrue(editsDirty(edits, tx(), zone))
    }

    @Test
    fun `a different minute dirty the sheet`() {
        assertTrue(editsDirty(Edits(menit = 10 * 60), tx(), zone))
    }

    @Test
    fun `picking otomatis is always a real change`() {
        // The sentinel can't collide with any stored minute — even a stored row
        // at the same wall-clock the sentinel represents must read as dirty.
        assertTrue(editsDirty(Edits(menit = MENIT_OTOMATIS), tx(), zone))
    }

    @Test
    fun `a trailing space is not an edit`() {
        val stored = tx(catatan = "tahu isi")
        val padding = Edits(catatan = "tahu isi ")
        assertFalse(editsDirty(padding, stored, zone))
    }

    @Test
    fun `blank over a stored note reads as an edit and blank over none is clean`() {
        assertTrue(editsDirty(Edits(catatan = ""), tx(catatan = "ada isi"), zone))
        assertFalse(editsDirty(Edits(catatan = ""), tx(catatan = null), zone))
    }

    @Test
    fun `a real note edit is dirty`() {
        assertTrue(editsDirty(Edits(catatan = "isi baru"), tx(catatan = "isi lama"), zone))
    }

    @Test
    fun `past-dated row counts its transcribed day, not the log day`() {
        val kemarin = today.minusDays(1)
        val past = tx(waktu = millis(today, 21, 0), tanggalTransaksi = kemarin.toEpochDay())
        // waktu is tomorrow-local... no: waktu says today 21:00, the transcript
        // says yesterday. The date shown and measured is yesterday.
        assertEquals(kemarin, tanggalTersimpan(past, zone))
        assertEquals(21 * 60, menitTersimpan(past, zone))

        // Editing the *same* transcribed day with the same minute is clean.
        val same = Edits(epochDay = kemarin.toEpochDay(), menit = 21 * 60)
        assertFalse(editsDirty(same, past, zone))
    }

    @Test
    fun `future row measures its own waktu day`() {
        val besok = today.plusDays(1)
        val future = tx(waktu = millis(besok, 8, 30))
        assertEquals(besok, tanggalTersimpan(future, zone))
        assertEquals(8 * 60 + 30, menitTersimpan(future, zone))
    }
}