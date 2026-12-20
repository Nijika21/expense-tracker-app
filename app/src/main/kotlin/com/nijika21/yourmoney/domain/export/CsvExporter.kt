package com.nijika21.yourmoney.domain.export

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure-Kotlin RFC 4180 CSV exporter with spreadsheet formula-injection neutralization. */
object CsvExporter {

    const val HEADER =
        "Tanggal,Waktu,Jenis,Dompet,Dompet Tujuan,Kategori,Keterangan,Nominal (IDR),Biaya Admin (IDR),Mata Uang Asal,Nominal Asal,Kurs,Sumber,Talangan,Catatan"

    private const val CRLF = "\r\n"
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val formulaLeadChars = charArrayOf('=', '+', '-', '@', '\t', '\r')
    private val formulaTrimmedChars = charArrayOf('=', '+', '-', '@')

    /**
     * Neutralizes spreadsheet formula prefixes (`=`, `+`, `-`, `@`, `\t`, `\r`, or leading
     * whitespace followed by `=`, `+`, `-`, `@`) and applies RFC 4180 quoting when required.
     */
    fun sanitizeCell(raw: String): String {
        val firstNonSpace = raw.trimStart().firstOrNull()
        val safe = if (
            raw.isNotEmpty() &&
            (raw[0] in formulaLeadChars || (firstNonSpace != null && firstNonSpace in formulaTrimmedChars))
        ) {
            "'$raw"
        } else {
            raw
        }
        val needsQuoting = safe.contains(',') ||
            safe.contains('"') ||
            safe.contains('\n') ||
            safe.contains('\r') ||
            safe.startsWith(' ') ||
            safe.endsWith(' ')
        return if (needsQuoting) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    /** Formats [transactions] as RFC 4180 CSV using `\r\n` line endings and a trailing `\r\n`. */
    fun export(
        transactions: List<Transaction>,
        walletNames: Map<String, String>,
        walletCurrencies: Map<String, String>,
        categoryNames: Map<String, String>,
        zone: ZoneId,
    ): String {
        val sb = StringBuilder(HEADER.length + 2 + transactions.size * 96)
        sb.append(HEADER).append(CRLF)
        for (tx in transactions) {
            val zoned = Instant.ofEpochMilli(tx.waktu).atZone(zone)
            val date = tx.tanggalTransaksi?.let(LocalDate::ofEpochDay) ?: zoned.toLocalDate()
            val tanggal = date.format(dateFormatter)
            val waktu = zoned.toLocalTime().format(timeFormatter)
            val jenis = when (tx.jenis) {
                Jenis.KELUAR -> "Keluar"
                Jenis.MASUK -> "Masuk"
                Jenis.PINDAH_DOMPET -> "Pindah dompet"
                Jenis.KOREKSI_NAIK -> "Koreksi naik"
                Jenis.KOREKSI_TURUN -> "Koreksi turun"
            }
            val dompet = walletNames[tx.walletId] ?: tx.walletId
            val dompetTujuan = tx.walletTujuanId?.let { walletNames[it] ?: it }.orEmpty()
            val kategori = tx.categoryId?.let { categoryNames[it] ?: it }.orEmpty()
            val mataUangAsal = if (tx.originalAmount != null) walletCurrencies[tx.walletId] ?: "IDR" else "IDR"
            val nominalAsal = if (tx.originalAmount != null) {
                CurrencyFormat.formatMinorBare(tx.originalAmount, mataUangAsal, grouped = false)
            } else {
                tx.nominal.toString()
            }
            val kurs = tx.rateSnapshot?.toString() ?: "1"
            val sumber = if (tx.sumber == Sumber.OTOMATIS) "Otomatis" else "Manual"
            val talangan = when (tx.talanganState) {
                TalanganState.OPEN -> "Belum lunas"
                TalanganState.SETTLED -> "Lunas"
                null -> ""
            }
            val catatan = tx.catatan.orEmpty()

            sb.append(sanitizeCell(tanggal)).append(',')
                .append(sanitizeCell(waktu)).append(',')
                .append(sanitizeCell(jenis)).append(',')
                .append(sanitizeCell(dompet)).append(',')
                .append(sanitizeCell(dompetTujuan)).append(',')
                .append(sanitizeCell(kategori)).append(',')
                .append(sanitizeCell(tx.keterangan)).append(',')
                .append(tx.nominal.toString()).append(',')
                .append(tx.biayaAdmin.toString()).append(',')
                .append(sanitizeCell(mataUangAsal)).append(',')
                .append(nominalAsal).append(',')
                .append(kurs).append(',')
                .append(sanitizeCell(sumber)).append(',')
                .append(sanitizeCell(talangan)).append(',')
                .append(sanitizeCell(catatan))
                .append(CRLF)
        }
        return sb.toString()
    }
}
