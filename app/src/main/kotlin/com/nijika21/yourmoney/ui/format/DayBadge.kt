package com.nijika21.yourmoney.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private fun resolveDay(tanggalTransaksi: Long?, waktu: Long, zone: ZoneId): LocalDate =
    tanggalTransaksi?.let(LocalDate::ofEpochDay)
        ?: LocalDate.ofInstant(Instant.ofEpochMilli(waktu), zone)

/** Relative day badge for past (`kemarin` / `N hari lalu`) or future (`besok` / `N hari lagi`) entries. */
fun dayBadge(tanggalTransaksi: Long?, waktu: Long, today: LocalDate, zone: ZoneId): String? {
    val day = resolveDay(tanggalTransaksi, waktu, zone)
    val daysAgo = ChronoUnit.DAYS.between(day, today)
    return when {
        tanggalTransaksi != null -> when {
            daysAgo <= 0 -> null
            daysAgo == 1L -> "kemarin"
            else -> "$daysAgo hari lalu"
        }
        daysAgo < 0 -> {
            val ahead = -daysAgo
            if (ahead == 1L) "besok" else "$ahead hari lagi"
        }
        else -> null
    }
}

/** Time countdown (`N menit lagi` / `N jam lagi`) for future-timed entries on [today]. */
fun waktuLagi(tanggalTransaksi: Long?, waktu: Long, now: Long, today: LocalDate, zone: ZoneId): String? {
    if (resolveDay(tanggalTransaksi, waktu, zone) != today) return null
    val sisaMenit = ChronoUnit.MINUTES.between(Instant.ofEpochMilli(now), Instant.ofEpochMilli(waktu))
    return when {
        sisaMenit <= 0 -> null
        sisaMenit < 60 -> "$sisaMenit menit lagi"
        else -> "${sisaMenit / 60} jam lagi"
    }
}
