package com.nijika21.yourmoney.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Shared by [dayBadge] and [waktuLagi]: a past-dated row is identified by its
 * `tanggalTransaksi` epoch day (`waktu` was saved as *today* so it counts here);
 * anything without one is dated by its own `waktu`. */
private fun resolveDay(tanggalTransaksi: Long?, waktu: Long, zone: ZoneId): LocalDate =
    tanggalTransaksi?.let(LocalDate::ofEpochDay)
        ?: LocalDate.ofInstant(Instant.ofEpochMilli(waktu), zone)

/**
 * §8.3's off-day badge. Pure so Home and every later caller share one label
 * set, and so it can be unit-tested.
 */
fun dayBadge(tanggalTransaksi: Long?, waktu: Long, today: LocalDate, zone: ZoneId): String? {
    val day = resolveDay(tanggalTransaksi, waktu, zone)
    val daysAgo = ChronoUnit.DAYS.between(day, today)
    return when {
        tanggalTransaksi != null -> when {
            daysAgo <= 0 -> null
            daysAgo == 1L -> "kemarin"
            else -> "$daysAgo hari yang lalu"
        }
        daysAgo < 0 -> {
            val ahead = -daysAgo
            if (ahead == 1L) "besok" else "$ahead hari lagi"
        }
        else -> null
    }
}

/**
 * A time-level countdown, meant to be appended alongside the literal clock
 * time rather than replace it — `"14:30 (2 jam lagi)"`. Scoped narrowly: only
 * for an entry whose own day (resolved the same way as [dayBadge]) is
 * *today*, and only while its time is still ahead of `now`. Elapsed time
 * today, or any other day, returns null — a multi-day-future entry keeps only
 * [dayBadge]'s label, never both stacked, since that function is null exactly
 * when the entry's own day is today, which is the one case this one requires.
 */
fun waktuLagi(tanggalTransaksi: Long?, waktu: Long, now: Long, today: LocalDate, zone: ZoneId): String? {
    if (resolveDay(tanggalTransaksi, waktu, zone) != today) return null
    val sisaMenit = ChronoUnit.MINUTES.between(Instant.ofEpochMilli(now), Instant.ofEpochMilli(waktu))
    return when {
        sisaMenit <= 0 -> null
        sisaMenit < 60 -> "$sisaMenit menit lagi"
        else -> "${sisaMenit / 60} jam lagi"
    }
}