package com.nijika21.yourmoney.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * §8.3's off-day badge. A past-dated row is identified by its
 * `tanggalTransaksi` epoch day (`waktu` was saved as *today* so it counts here);
 * anything without one is dated by its own `waktu`, which is how a future MANUAL
 * row earns its countdown. Pure so Home and every later caller share one label
 * set, and so it can be unit-tested.
 */
fun dayBadge(tanggalTransaksi: Long?, waktu: Long, today: LocalDate, zone: ZoneId): String? {
    val day = tanggalTransaksi?.let(LocalDate::ofEpochDay)
        ?: LocalDate.ofInstant(Instant.ofEpochMilli(waktu), zone)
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