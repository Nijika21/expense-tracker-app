package com.nijika21.yourmoney.platform.pdf

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.nijika21.yourmoney.domain.ledger.MonthlySummaryData
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatDate
import com.nijika21.yourmoney.ui.format.formatDateTime
import com.nijika21.yourmoney.ui.format.formatHero
import com.nijika21.yourmoney.ui.format.formatRowAmount
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Generates a print-ready A4 monthly PDF and saves it to `Documents/Your Money/Riwayat/YYYY-MM.pdf`. */
@Singleton
class MonthlyPdfGenerator @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun generateAndSave(
        summary: MonthlySummaryData,
        transactions: List<Transaction>,
        walletNames: Map<String, String>,
        zone: ZoneId,
        categoryNames: Map<String, String> = emptyMap(),
    ): Uri {
        val doc = PdfDocument()
        try {
            renderPages(doc, summary, transactions.filterNot { it.isDeleted }, walletNames, zone, categoryNames)
            val fileName = "${summary.yearMonth}.pdf"
            return saveToDocuments(doc, fileName)
        } finally {
            doc.close()
        }
    }

    private fun renderPages(
        doc: PdfDocument,
        summary: MonthlySummaryData,
        transactions: List<Transaction>,
        walletNames: Map<String, String>,
        zone: ZoneId,
        categoryNames: Map<String, String>,
    ) {
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 22, 31)
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 22, 31)
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(38, 43, 54)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(108, 114, 127)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 22, 31)
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.rgb(220, 224, 232)
            strokeWidth = 0.8f
        }
        val cardPaint = Paint().apply {
            color = Color.rgb(244, 246, 250)
            style = Paint.Style.FILL
        }

        val contentWidth = PAGE_W - MARGIN * 2f
        val monthTitle = summary.yearMonth.format(MONTH_FORMAT)
            .replaceFirstChar { it.uppercase(ID_LOCALE) }

        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN

        // Header
        canvas.drawText("Your Money", MARGIN, y + 14f, titlePaint)
        canvas.drawText("Ringkasan $monthTitle", MARGIN, y + 30f, mutedPaint)
        y += 44f

        // Summary box
        canvas.drawRoundRect(MARGIN, y, PAGE_W - MARGIN, y + 84f, 8f, 8f, cardPaint)
        val col1 = MARGIN + 14f
        val col2 = PAGE_W / 2f + 8f
        canvas.drawText("Masuk", col1, y + 20f, mutedPaint)
        canvas.drawText(formatHero(summary.totalMasuk), col1, y + 34f, headingPaint)
        canvas.drawText("Keluar", col2, y + 20f, mutedPaint)
        canvas.drawText(formatHero(summary.totalKeluar), col2, y + 34f, headingPaint)

        canvas.drawText("Non-tunai", col1, y + 56f, mutedPaint)
        canvas.drawText(formatHero(summary.keluarNonTunai), col1, y + 70f, bodyPaint)
        canvas.drawText("Tunai", col2, y + 56f, mutedPaint)
        canvas.drawText(formatHero(summary.keluarTunai), col2, y + 70f, bodyPaint)
        y += 100f

        // Highlights
        canvas.drawText("Sorotan Bulan", MARGIN, y, headingPaint)
        y += 14f
        canvas.drawText(
            ellipsize(
                "Rata-rata per hari: ${formatHero(summary.rataRataPerHari)}  ·  Total transaksi: ${summary.jumlahTransaksi}",
                bodyPaint,
                contentWidth,
            ),
            MARGIN,
            y,
            bodyPaint,
        )
        y += 14f
        summary.hariPalingBoros?.let {
            canvas.drawText(
                ellipsize("Pengeluaran harian tertinggi: ${formatDate(it.date)} (${formatHero(it.totalKeluar)})", bodyPaint, contentWidth),
                MARGIN,
                y,
                bodyPaint,
            )
            y += 14f
        }
        summary.pengeluaranTerbesar?.let {
            val wName = walletNames[it.walletId] ?: it.walletId
            canvas.drawText(
                ellipsize(
                    "Pengeluaran terbesar: ${it.keterangan.ifBlank { "Keluar" }} ($wName) — ${formatHero(it.nominal)}",
                    bodyPaint,
                    contentWidth,
                ),
                MARGIN,
                y,
                bodyPaint,
            )
            y += 14f
        }
        if (summary.totalBiayaAdmin > 0L) {
            canvas.drawText(
                ellipsize(
                    "Total biaya admin: ${formatHero(summary.totalBiayaAdmin)} (${summary.jumlahTransaksiBiaya} transaksi)",
                    bodyPaint,
                    contentWidth,
                ),
                MARGIN,
                y,
                bodyPaint,
            )
            y += 14f
        }
        y += 10f

        fun finishAndStartNewPage() {
            canvas.drawText("Halaman $pageNumber", PAGE_W - MARGIN, PAGE_H - 22f, amountPaint)
            doc.finishPage(page)
            pageNumber++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            canvas = page.canvas
            y = MARGIN
        }

        if (summary.categoryBreakdown.isNotEmpty()) {
            val catMetaX = MARGIN + 260f
            val catNameMaxW = catMetaX - MARGIN - 12f
            val catMetaMaxW = 110f

            fun drawCategoryHeader() {
                canvas.drawText("PENGELUARAN PER KATEGORI", MARGIN, y, headingPaint)
                y += 10f
                canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
                y += 14f
            }

            if (y + 40f > PAGE_H - MARGIN - 24f) {
                finishAndStartNewPage()
            }
            drawCategoryHeader()
            for (item in summary.categoryBreakdown) {
                if (y + 16f > PAGE_H - MARGIN - 24f) {
                    finishAndStartNewPage()
                    drawCategoryHeader()
                }
                val label = item.categoryId?.let { categoryNames[it] } ?: "Tanpa kategori"
                val meta = "${item.sharePercent}% (${item.count}x)"
                canvas.drawText(ellipsize(label, bodyPaint, catNameMaxW), MARGIN, y, bodyPaint)
                canvas.drawText(ellipsize(meta, mutedPaint, catMetaMaxW), catMetaX, y, mutedPaint)
                canvas.drawText(Rupiah.format(item.total), PAGE_W - MARGIN, y, amountPaint)
                y += 15f
            }
            y += 12f
        }

        val descX = MARGIN + 96f
        val walletX = MARGIN + 306f
        val descMaxW = walletX - descX - 8f
        val walletMaxW = 104f

        fun drawTableHeader() {
            canvas.drawText("Daftar Transaksi", MARGIN, y, headingPaint)
            y += 12f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 14f
            canvas.drawText("Tanggal", MARGIN, y, mutedPaint)
            canvas.drawText("Keterangan", descX, y, mutedPaint)
            canvas.drawText("Dompet", walletX, y, mutedPaint)
            canvas.drawText("Nominal", PAGE_W - MARGIN, y, amountPaint)
            y += 6f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 14f
        }

        if (transactions.isEmpty()) {
            if (y + 32f > PAGE_H - MARGIN - 24f) {
                finishAndStartNewPage()
            }
            canvas.drawText("Daftar Transaksi", MARGIN, y, headingPaint)
            y += 16f
            canvas.drawText("Belum ada transaksi pada bulan ini.", MARGIN, y, mutedPaint)
        } else {
            val firstRowHeight = if (transactions.first().catatan.isNullOrBlank()) 16f else 26f
            if (y + 46f + firstRowHeight > PAGE_H - MARGIN - 24f) {
                finishAndStartNewPage()
            }
            drawTableHeader()
            for (tx in transactions) {
                val note = tx.catatan
                    ?.replace('\n', ' ')
                    ?.replace('\r', ' ')
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                val rowHeight = if (note != null) 26f else 16f
                if (y + rowHeight > PAGE_H - MARGIN - 24f) {
                    finishAndStartNewPage()
                    drawTableHeader()
                }
                val txZoned = Instant.ofEpochMilli(tx.waktu).atZone(zone)
                val effectiveMillis = tx.tanggalTransaksi?.let { epochDay ->
                    val effDate = LocalDate.ofEpochDay(epochDay)
                    if (effDate != txZoned.toLocalDate()) {
                        effDate.atTime(txZoned.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
                    } else {
                        tx.waktu
                    }
                } ?: tx.waktu
                val dateStr = formatDateTime(effectiveMillis, zone)
                val baseLabel = displayKeterangan(tx.keterangan, tx.jenis)
                val feeNote = tx.biayaAdmin.takeIf { it > 0L }?.let { " (+${Rupiah.grouped(it)})" } ?: ""
                val descStr = if (feeNote.isEmpty()) {
                    ellipsize(baseLabel, bodyPaint, descMaxW)
                } else {
                    val feeW = bodyPaint.measureText(feeNote)
                    val avail = (descMaxW - feeW).coerceAtLeast(36f)
                    ellipsize(baseLabel, bodyPaint, avail) + feeNote
                }
                val rawWallet = if (tx.jenis == Jenis.PINDAH_DOMPET && tx.walletTujuanId != null) {
                    "${walletNames[tx.walletId] ?: tx.walletId} \u2192 ${walletNames[tx.walletTujuanId] ?: tx.walletTujuanId}"
                } else {
                    walletNames[tx.walletId] ?: tx.walletId
                }
                val walletStr = ellipsize(rawWallet, bodyPaint, walletMaxW)
                val amtStr = formatRowAmount(tx.jenis, tx.nominal)

                canvas.drawText(dateStr, MARGIN, y, mutedPaint)
                canvas.drawText(descStr, descX, y, bodyPaint)
                canvas.drawText(walletStr, walletX, y, bodyPaint)
                canvas.drawText(amtStr, PAGE_W - MARGIN, y, amountPaint)
                if (note != null) {
                    canvas.drawText(ellipsize(note, mutedPaint, descMaxW), descX, y + 11f, mutedPaint)
                }
                y += rowHeight
            }
        }

        canvas.drawText("Halaman $pageNumber", PAGE_W - MARGIN, PAGE_H - 22f, amountPaint)
        doc.finishPage(page)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "\u2026"
        val ellipsisW = paint.measureText(ellipsis)
        val count = paint.breakText(text, true, (maxWidth - ellipsisW).coerceAtLeast(0f), null)
        return text.take(count.coerceAtLeast(0)).trimEnd() + ellipsis
    }

    private fun saveToDocuments(doc: PdfDocument, fileName: String): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/Your Money/Riwayat/"

        // Try overwriting an existing MediaStore row for the same month first.
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val existingUri = resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            selection,
            arrayOf(fileName, relativePath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                Uri.withAppendedPath(collection, cursor.getLong(0).toString())
            } else {
                null
            }
        }

        if (existingUri != null) {
            try {
                resolver.openOutputStream(existingUri, "wt")?.use { out ->
                    doc.writeTo(out)
                } ?: throw FileNotFoundException("OutputStream null")
                return existingUri
            } catch (_: FileNotFoundException) {
                runCatching { resolver.delete(existingUri, null, null) }
            } catch (_: SecurityException) {
                runCatching { resolver.delete(existingUri, null, null) }
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val insertedUri = resolver.insert(collection, values)
            ?: error("Gagal membuat file PDF di folder Documents.")

        return try {
            resolver.openOutputStream(insertedUri, "wt")?.use { out ->
                doc.writeTo(out)
            } ?: error("Gagal menyimpan file PDF.")
            resolver.update(
                insertedUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            insertedUri
        } catch (err: Exception) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw err
        }
    }

    private companion object {
        const val PAGE_W = 595
        const val PAGE_H = 842
        const val MARGIN = 36f
        val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
        val MONTH_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
    }
}
