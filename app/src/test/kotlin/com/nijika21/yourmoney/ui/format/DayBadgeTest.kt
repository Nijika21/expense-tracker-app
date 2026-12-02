package com.nijika21.yourmoney.ui.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** §8.3 badge derivation — the labels Home puts under an off-day row. */
class DayBadgeTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 9, 15)

    private fun millis(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun `today (no tanggalTransaksi) has no badge`() {
        assertNull(dayBadge(null, millis(today), today, zone))
    }

    @Test
    fun `a row with nonzero waktu hours still resolves its own day`() {
        // 09:40 UTC on today — the badge must compare days, not millis.
        val at = today.atStartOfDay(zone).plusHours(9).plusMinutes(40).toInstant().toEpochMilli()
        assertNull(dayBadge(null, at, today, zone))
    }

    @Test
    fun `past logs badge kemarin then 2 and 3 hari yang lalu`() {
        val kemarin = today.minusDays(1)
        assertEquals("kemarin", dayBadge(kemarin.toEpochDay(), millis(today), today, zone))
        assertEquals("2 hari yang lalu", dayBadge(today.minusDays(2).toEpochDay(), millis(today), today, zone))
        assertEquals("3 hari yang lalu", dayBadge(today.minusDays(3).toEpochDay(), millis(today), today, zone))
    }

    @Test
    fun `past badge ignores waktu when tanggalTransaksi is set`() {
        // waktu says yesterday, but the transcribed day says 5 days ago — the
        // real day wins, because that is the column §8.3 wrote.
        val limaHari = today.minusDays(5).toEpochDay()
        assertEquals("5 hari yang lalu", dayBadge(limaHari, millis(today.minusDays(1)), today, zone))
    }

    @Test
    fun `a tanggalTransaksi of today stays bare`() {
        assertNull(dayBadge(today.toEpochDay(), millis(today), today, zone))
    }

    @Test
    fun `future rows count down besok then n hari lagi`() {
        assertEquals("besok", dayBadge(null, millis(today.plusDays(1)), today, zone))
        assertEquals("2 hari lagi", dayBadge(null, millis(today.plusDays(2)), today, zone))
        assertEquals("3 hari lagi", dayBadge(null, millis(today.plusDays(3)), today, zone))
    }

    @Test
    fun `a future tanggalTransaksi never happens - save semantics forbid it`() {
        // Defensive: the (unreachable) future timestamp in the transcription
        // column must not print a backwards "days ago" label.
        val future = today.plusDays(2)
        assertNull(dayBadge(future.toEpochDay(), millis(today), today, zone))
    }

    private fun at(hour: Int, minute: Int) = today.atStartOfDay(zone).plusHours(hour.toLong()).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

    @Test
    fun `an hours-away today entry counts down in jam`() {
        val now = at(10, 0)
        assertEquals("2 jam lagi", waktuLagi(null, at(12, 0), now, today, zone))
    }

    @Test
    fun `a minutes-away today entry counts down in menit, rounding down at the jam boundary`() {
        val now = at(10, 0)
        assertEquals("45 menit lagi", waktuLagi(null, at(10, 45), now, today, zone))
        assertEquals("1 jam lagi", waktuLagi(null, at(11, 0), now, today, zone))
    }

    @Test
    fun `elapsed time today has no countdown`() {
        val now = at(10, 0)
        assertNull(waktuLagi(null, at(9, 59), now, today, zone))
        assertNull(waktuLagi(null, now, now, today, zone))
    }

    @Test
    fun `a multi-day-future entry has no countdown - dayBadge owns that case alone`() {
        val now = at(10, 0)
        assertNull(waktuLagi(null, millis(today.plusDays(1)), now, today, zone))
    }

    @Test
    fun `a backdated tanggalTransaksi that resolves to today still counts down`() {
        val now = at(10, 0)
        assertEquals("2 jam lagi", waktuLagi(today.toEpochDay(), at(12, 0), now, today, zone))
    }
}