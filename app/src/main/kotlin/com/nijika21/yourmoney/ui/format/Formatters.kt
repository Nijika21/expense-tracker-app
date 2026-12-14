package com.nijika21.yourmoney.ui.format

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.money.Rupiah
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val indonesian: Locale = Locale.forLanguageTag("id-ID")

private val dayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", indonesian)
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", indonesian)
private val dateTimeFormat = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", indonesian)
private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", indonesian)

fun formatDay(millis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(millis).atZone(zone).format(dayFormat)

fun formatClock(millis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(millis).atZone(zone).format(clockFormat)

fun formatDateTime(millis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(millis).atZone(zone).format(dateTimeFormat)

fun formatDate(date: LocalDate): String = date.format(dateFormat)

/** Signed bare grouped amount for ledger rows (`PINDAH_DOMPET` stays unsigned). */
fun formatRowAmount(jenis: Jenis, nominal: Long): String = when (jenis) {
    Jenis.PINDAH_DOMPET -> Rupiah.grouped(nominal)
    else -> formatSignedBare(jenis.effectOnSource(nominal))
}

/** `45000` -> `"+45.000"`, `-45000` -> `"−45.000"`, `0` -> `"0"`. */
fun formatSignedBare(amount: Long): String = when {
    amount > 0 -> "+" + Rupiah.grouped(amount)
    amount < 0 -> Rupiah.MINUS + Rupiah.grouped(amount).removePrefix("-")
    else -> "0"
}

/** Hero rupiah format with space (`"Rp 3.515.000"`). */
fun formatHero(amount: Long): String =
    if (amount < 0) Rupiah.MINUS + "Rp " + Rupiah.grouped(amount).removePrefix("-")
    else "Rp " + Rupiah.grouped(amount)

/** Fallback row title when the user left `keterangan` blank. */
fun displayKeterangan(keterangan: String, jenis: Jenis): String =
    keterangan.ifBlank {
        when (jenis) {
            Jenis.MASUK -> "Masuk"
            Jenis.KELUAR -> "Keluar"
            Jenis.PINDAH_DOMPET -> "Pindah dompet"
            Jenis.KOREKSI_NAIK, Jenis.KOREKSI_TURUN -> "Koreksi"
        }
    }
