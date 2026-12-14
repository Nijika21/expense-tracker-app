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
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.format.displayKeterangan
import com.nijika21.yourmoney.ui.format.formatDate
import com.nijika21.yourmoney.ui.format.formatDateTime
import com.nijika21.yourmoney.ui.format.formatHero
import com.nijika21.yourmoney.ui.format.formatRowAmount
import dagger.hilt.android.qualifiers.ApplicationContext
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
    ): Uri {
        val doc = PdfDocument()
        try {
            renderPages(doc, summary, transactions.filterNot { it.isDeleted }, walletNames, zone)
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
            "Rata-rata per hari: ${formatHero(summary.rataRataPerHari)}  ·  Total transaksi: ${summary.jumlahTransaksi}",
            MARGIN,
            y,
            bodyPaint,
        )
        y += 14f
        summary.hariPalingBoros?.let {
            canvas.drawText(
                "Hari paling boros: ${formatDate(it.date)} (${formatHero(it.totalKeluar)})",
                MARGIN,
                y,
                bodyPaint,
            )
            y += 14f
        }
        summary.pengeluaranTerbesar?.let {
            val wName = walletNames[it.walletId] ?: it.walletId
            canvas.drawText(
                "Pengeluaran terbesar: ${it.keterangan.ifBlank { "Keluar" }} ($wName) — ${formatHero(it.nominal)}",
                MARGIN,
                y,
                bodyPaint,
            )
            y += 14f
        }
        if (summary.totalBiayaAdmin > 0L) {
            canvas.drawText(
                "Total biaya admin: ${formatHero(summary.totalBiayaAdmin)} (${summary.jumlahTransaksiBiaya} transaksi)",
                MARGIN,
                y,
                bodyPaint,
            )
            y += 14f
        }
        y += 10f

        // Transaction table header
        fun drawTableHeader() {
            canvas.drawText("Daftar Transaksi", MARGIN, y, headingPaint)
            y += 12f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 14f
            canvas.drawText("Tanggal", MARGIN, y, mutedPaint)
            canvas.drawText("Keterangan", MARGIN + 98f, y, mutedPaint)
            canvas.drawText("Dompet", MARGIN + 310f, y, mutedPaint)
            canvas.drawText("Nominal", PAGE_W - MARGIN, y, amountPaint)
            y += 6f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 14f
        }

        drawTableHeader()

        for (tx in transactions) {
            if (y > PAGE_H - MARGIN - 24f) {
                canvas.drawText("Halaman $pageNumber", PAGE_W - MARGIN, PAGE_H - 22f, amountPaint)
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
                drawTableHeader()
            }
            val dateStr = formatDateTime(tx.waktu, zone)
            val label = displayKeterangan(tx.keterangan, tx.jenis).take(34)
            val walletStr = (walletNames[tx.walletId] ?: tx.walletId).take(14)
            val amtStr = formatRowAmount(tx.jenis, tx.nominal)
            val feeNote = tx.biayaAdmin.takeIf { it > 0L }?.let { " (+${Rupiah.grouped(it)})" } ?: ""

            canvas.drawText(dateStr, MARGIN, y, mutedPaint)
            canvas.drawText("$label$feeNote".take(36), MARGIN + 98f, y, bodyPaint)
            canvas.drawText(walletStr, MARGIN + 310f, y, bodyPaint)
            canvas.drawText(amtStr, PAGE_W - MARGIN, y, amountPaint)
            y += 16f
        }

        canvas.drawText("Halaman $pageNumber", PAGE_W - MARGIN, PAGE_H - 22f, amountPaint)
        doc.finishPage(page)
    }

    private fun saveToDocuments(doc: PdfDocument, fileName: String): Uri {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/Your Money/Riwayat/"

        // Replace existing PDF for the same month to avoid duplicate "(1)" files.
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val existingUri = resolver.query(
            MediaStore.Files.getContentUri("external"),
            arrayOf(MediaStore.MediaColumns._ID),
            selection,
            arrayOf(fileName, relativePath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                Uri.withAppendedPath(MediaStore.Files.getContentUri("external"), id.toString())
            } else {
                null
            }
        }

        val targetUri = existingUri ?: resolver.insert(
            MediaStore.Files.getContentUri("external"),
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            },
        ) ?: error("Gagal membuat file PDF di Documents")

        resolver.openOutputStream(targetUri, "wt")?.use { out ->
            doc.writeTo(out)
        } ?: error("Gagal menulis file PDF")

        return targetUri
    }

    private companion object {
        const val PAGE_W = 595
        const val PAGE_H = 842
        const val MARGIN = 36f
        val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
        val MONTH_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
    }
}
