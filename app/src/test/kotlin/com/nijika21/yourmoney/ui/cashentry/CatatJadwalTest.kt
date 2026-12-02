package com.nijika21.yourmoney.ui.cashentry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** §8.3 save semantics — the exact (waktu, tanggalTransaksi) Catat stores. */
class CatatJadwalTest {

    private val zone: ZoneId = ZoneId.of("Asia/Jakarta")
    private val today: LocalDate = LocalDate.of(2026, 9, 15)

    private fun millis(date: LocalDate, menit: Int): Long =
        date.atTime(LocalTime.ofSecondOfDay(menit * 60L)).atZone(zone).toInstant().toEpochMilli()

    private fun menitNow(clock: String): Int =
        LocalTime.parse(clock).let { it.hour * 60 + it.minute }

    @Test
    fun `past date stores waktu on today and the picked day in tanggalTransaksi`() {
        val duaHari = today.minusDays(2)
        val jadwal = catatJadwal(duaHari, today, menit = 14 * 60 + 5, nowMenit = 0, zone = zone)
        assertEquals(millis(today, 14 * 60 + 5), jadwal.waktuMillis)
        assertEquals(duaHari.toEpochDay(), jadwal.tanggalTransaksi)
    }

    @Test
    fun `today keeps waktu on today and no tanggalTransaksi`() {
        val jadwal = catatJadwal(today, today, menit = 9 * 60, nowMenit = 0, zone = zone)
        assertEquals(millis(today, 9 * 60), jadwal.waktuMillis)
        assertNull(jadwal.tanggalTransaksi)
    }

    @Test
    fun `future date keeps the chosen day and no tanggalTransaksi`() {
        val besok = today.plusDays(1)
        val jadwal = catatJadwal(besok, today, menit = 8 * 60 + 30, nowMenit = 0, zone = zone)
        assertEquals(millis(besok, 8 * 60 + 30), jadwal.waktuMillis)
        assertNull(jadwal.tanggalTransaksi)
    }

    @Test
    fun `otomatis time uses the live clock reading (nowMenit)`() {
        val hojeMenit = menitNow("11:42")
        val jadwal = catatJadwal(today, today, menit = null, nowMenit = hojeMenit, zone = zone)
        assertEquals(millis(today, hojeMenit), jadwal.waktuMillis)
    }

    @Test
    fun `otomatis on a past date lands the live clock on today`() {
        val hojeMenit = menitNow("07:15")
        val jadwal = catatJadwal(today.minusDays(4), today, menit = null, nowMenit = hojeMenit, zone = zone)
        assertEquals(millis(today, hojeMenit), jadwal.waktuMillis)
        assertEquals(today.minusDays(4).toEpochDay(), jadwal.tanggalTransaksi)
    }

    @Test
    fun `minutes clamp into a real clock`() {
        val jadwal = catatJadwal(today, today, menit = 2000, nowMenit = 0, zone = zone)
        assertEquals(millis(today, 23 * 60 + 59), jadwal.waktuMillis)
    }

    @Test
    fun `epoch millis are zoned - Jakarta evening is not next-day UTC`() {
        val todayMenit = LocalTime.of(20, 0) // 20:00 WIB = 13:00 UTC, same day
        val jadwal = catatJadwal(today, today, menit = todayMenit.hour * 60, nowMenit = 0, zone = zone)
        assertEquals(Instant.ofEpochMilli(jadwal.waktuMillis).atZone(zone).toLocalDate(), today)
    }
}