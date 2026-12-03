package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.FinancialSummary
import com.example.domain.model.Product
import com.example.domain.model.TransactionRecord
import java.io.File
import java.io.FileOutputStream

object PdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    data class AccRow(
        val label: String,
        val amount: Long?,
        val isGroupHeader: Boolean = false,
        val isTotal: Boolean = false
    )

    data class SoldItemPdfRow(
        val trxLabel: String,
        val kasir: String,
        val itemName: String,
        val qtyLabel: String,
        val qty: Int,
        val subtotal: Long
    )

    data class LabelSlot(
        val pageIndex: Int,
        val row: Int,
        val col: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val centerX: Float get() = (left + right) / 2f
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    fun buildAccountingRows(summary: FinancialSummary): List<AccRow> {
        val totalPendapatan = summary.pemasukanPenjualan + summary.kasMasukLain
        val totalPengeluaran = summary.kasKeluar
        return listOf(
            AccRow("A. PENDAPATAN", null, isGroupHeader = true),
            AccRow("   Pendapatan Penjualan (${summary.totalTransaksiSelesai} transaksi selesai)", summary.pemasukanPenjualan),
            AccRow("   Pendapatan / Kas Masuk Lain-lain", summary.kasMasukLain),
            AccRow("   Total Pendapatan", totalPendapatan, isTotal = true),
            AccRow("B. PENGELUARAN", null, isGroupHeader = true),
            AccRow("   Pengeluaran / Kas Keluar Operasional", -totalPengeluaran),
            AccRow("   Total Pengeluaran", -totalPengeluaran, isTotal = true),
            AccRow("C. LABA BERSIH / SALDO BERSIH PERIODE", summary.labaBersih, isTotal = true),
            AccRow("D. POSISI KAS AKHIR", null, isGroupHeader = true),
            AccRow("   Saldo Kas Tunai", summary.saldoTunai),
            AccRow("   Saldo Kas Non-Tunai (QRIS / Transfer)", summary.saldoNonTunai),
            AccRow("   TOTAL SALDO KAS", summary.totalSaldo, isTotal = true)
        )
    }

    fun buildSoldItemRows(transactions: List<TransactionRecord>): List<SoldItemPdfRow> {
        val soldRows = mutableListOf<SoldItemPdfRow>()
        transactions.forEach { t ->
            val items = t.parseItems()
            if (items.isEmpty()) {
                soldRows.add(
                    SoldItemPdfRow(
                        trxLabel = "${t.tanggal} ${t.idTransaksi.takeLast(6)}",
                        kasir = t.kasir,
                        itemName = t.metodePesanan.ifBlank { "Transaksi" },
                        qtyLabel = "1",
                        qty = 1,
                        subtotal = t.totalHarga
                    )
                )
            } else {
                items.forEachIndexed { i, item ->
                    soldRows.add(
                        SoldItemPdfRow(
                            trxLabel = if (i == 0) "${t.tanggal} ${t.idTransaksi.takeLast(6)}" else "  \"",
                            kasir = if (i == 0) t.kasir else "",
                            itemName = item.namaProduk,
                            qtyLabel = "${item.qty} ${item.satuan}",
                            qty = item.qty,
                            subtotal = item.subtotal
                        )
                    )
                }
            }
        }
        return soldRows
    }

    fun computeLabelIsi10Slots(itemCount: Int): List<LabelSlot> {
        if (itemCount <= 0) return emptyList()
        val cols = 2
        val rowsPerPage = 5
        val perPage = cols * rowsPerPage
        val pageMarginX = 28f
        val pageMarginY = 28f
        val gapX = 14f
        val gapY = 10f
        val cellW = (PAGE_WIDTH - pageMarginX * 2f - gapX * (cols - 1)) / cols
        val cellH = (PAGE_HEIGHT - pageMarginY * 2f - gapY * (rowsPerPage - 1)) / rowsPerPage

        return (0 until itemCount).map { globalIdx ->
            val pageIndex = globalIdx / perPage
            val idxInPage = globalIdx % perPage
            val col = idxInPage % cols
            val row = idxInPage / cols
            val left = pageMarginX + col * (cellW + gapX)
            val top = pageMarginY + row * (cellH + gapY)
            LabelSlot(
                pageIndex = pageIndex,
                row = row,
                col = col,
                left = left,
                top = top,
                right = left + cellW,
                bottom = top + cellH
            )
        }
    }

    /**
     * Export Laporan Keuangan Standar Akuntansi / Ahli Ekonomi:
     * - Header laporan dengan garis ganda
     * - Tabel 1: Ikhtisar Laba/Rugi & Arus Kas (Pendapatan, Pengeluaran, Saldo Bersih, Posisi Kas)
     * - Tabel 2: Rincian Penjualan & Barang Terjual (Tanggal/ID, Kasir, Nama Barang, Qty, Subtotal) + Total
     * - Tabel 3: Rincian Arus Kas Lain + Total
     * Angka rata kanan dengan pemisah ribuan, teks rata kiri.
     */
    fun exportFinancialReportPdf(
        context: Context,
        storeName: String,
        periodLabel: String,
        summary: FinancialSummary,
        transactions: List<TransactionRecord>,
        cashFlows: List<CashFlowRecord>
    ): File {
        val doc = PdfDocument()
        try {
        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas
        var y = MARGIN

        val contentRight = PAGE_WIDTH - MARGIN
        val contentWidth = contentRight - MARGIN

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E3A8A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableHeaderText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableHeaderRight = Paint(tableHeaderText).apply {
            textAlign = Paint.Align.RIGHT
        }
        val cellLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9f
        }
        val cellLeftBold = Paint(cellLeft).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.parseColor("#0F172A")
        }
        val cellRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9f
            textAlign = Paint.Align.RIGHT
        }
        val cellRightBold = Paint(cellRight).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerBg = Paint().apply { color = Color.parseColor("#E2E8F0") }
        val zebraBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val totalBg = Paint().apply { color = Color.parseColor("#DBEAFE") }
        val ruleThick = Paint().apply {
            color = Color.parseColor("#1E293B")
            strokeWidth = 1.4f
        }
        val ruleThin = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.7f
        }

        fun ensureSpace(needed: Float, onNewPage: (() -> Unit)? = null) {
            if (y + needed > PAGE_HEIGHT - MARGIN - 18f) {
                canvas.drawText("Halaman $pageNum • Dicetak ${Formatters.todayDate()} ${Formatters.currentTime()}", MARGIN, PAGE_HEIGHT - 16f, subtitlePaint)
                doc.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                y = MARGIN
                onNewPage?.invoke()
            }
        }

        // Report Header
        canvas.drawText(storeName.ifBlank { "KASIR KU" }.uppercase(), MARGIN, y + 14f, titlePaint)
        y += 20f
        canvas.drawText("LAPORAN KEUANGAN & RINCIAN PENJUALAN (STANDAR AKUNTANSI)", MARGIN, y + 10f, sectionPaint)
        y += 14f
        canvas.drawText("Periode: $periodLabel  |  Satuan: Rupiah (IDR)", MARGIN, y + 10f, subtitlePaint)
        y += 16f
        canvas.drawLine(MARGIN, y, contentRight, y, ruleThick)
        canvas.drawLine(MARGIN, y + 2.5f, contentRight, y + 2.5f, ruleThin)
        y += 14f

        // TABLE 1: IKHTISAR KEUANGAN
        canvas.drawText("I. IKHTISAR PENDAPATAN, PENGELUARAN & POSISI SALDO", MARGIN, y + 10f, sectionPaint)
        y += 16f

        val t1HeaderH = 20f
        canvas.drawRect(MARGIN, y, contentRight, y + t1HeaderH, headerBg)
        canvas.drawLine(MARGIN, y, contentRight, y, ruleThick)
        canvas.drawLine(MARGIN, y + t1HeaderH, contentRight, y + t1HeaderH, ruleThick)
        canvas.drawText("Akun / Uraian", MARGIN + 8f, y + 13.5f, tableHeaderText)
        canvas.drawText("Jumlah (Rp)", contentRight - 8f, y + 13.5f, tableHeaderRight)
        y += t1HeaderH

        val accRows = buildAccountingRows(summary)

        accRows.forEachIndexed { idx, row ->
            val rowH = if (row.isTotal) 20f else 17f
            ensureSpace(rowH + 4f)
            when {
                row.isTotal -> canvas.drawRect(MARGIN, y, contentRight, y + rowH, totalBg)
                row.isGroupHeader || idx % 2 == 1 -> canvas.drawRect(MARGIN, y, contentRight, y + rowH, zebraBg)
            }
            val labelPaint = if (row.isGroupHeader || row.isTotal) cellLeftBold else cellLeft
            canvas.drawText(row.label, MARGIN + 8f, y + 12.5f, labelPaint)
            if (row.amount != null) {
                val valPaint = if (row.isTotal) cellRightBold else cellRight
                canvas.drawText(Formatters.number(row.amount), contentRight - 8f, y + 12.5f, valPaint)
            }
            canvas.drawLine(MARGIN, y + rowH, contentRight, y + rowH, if (row.isTotal) ruleThick else ruleThin)
            y += rowH
        }

        y += 18f

        // TABLE 2: RINCIAN BARANG TERJUAL
        val soldHeaderDraw: () -> Unit = {
            canvas.drawText("II. RINCIAN PENJUALAN & BARANG TERJUAL", MARGIN, y + 10f, sectionPaint)
            y += 16f
            val hH = 20f
            canvas.drawRect(MARGIN, y, contentRight, y + hH, headerBg)
            canvas.drawLine(MARGIN, y, contentRight, y, ruleThick)
            canvas.drawLine(MARGIN, y + hH, contentRight, y + hH, ruleThick)
            canvas.drawText("Tgl / Trx", MARGIN + 6f, y + 13.5f, tableHeaderText)
            canvas.drawText("Kasir", MARGIN + 112f, y + 13.5f, tableHeaderText)
            canvas.drawText("Nama Barang", MARGIN + 185f, y + 13.5f, tableHeaderText)
            canvas.drawText("Qty", MARGIN + 412f, y + 13.5f, tableHeaderRight)
            canvas.drawText("Subtotal (Rp)", contentRight - 6f, y + 13.5f, tableHeaderRight)
            y += hH
        }

        ensureSpace(50f)
        soldHeaderDraw()

        val soldRows = buildSoldItemRows(transactions)

        if (soldRows.isEmpty()) {
            val rowH = 18f
            canvas.drawText("Tidak ada rincian penjualan pada periode ini.", MARGIN + 6f, y + 12f, subtitlePaint)
            y += rowH
        } else {
            var totalQty = 0
            var totalSales = 0L
            soldRows.forEachIndexed { idx, r ->
                val rowH = 16.5f
                ensureSpace(rowH + 22f, onNewPage = soldHeaderDraw)
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, contentRight, y + rowH, zebraBg)
                }
                canvas.drawText(r.trxLabel.take(18), MARGIN + 6f, y + 12f, cellLeft)
                canvas.drawText(r.kasir.take(11), MARGIN + 112f, y + 12f, cellLeft)
                canvas.drawText(r.itemName.take(30), MARGIN + 185f, y + 12f, cellLeft)
                canvas.drawText(r.qtyLabel.take(10), MARGIN + 412f, y + 12f, cellRight)
                canvas.drawText(Formatters.number(r.subtotal), contentRight - 6f, y + 12f, cellRight)
                canvas.drawLine(MARGIN, y + rowH, contentRight, y + rowH, ruleThin)
                totalQty += r.qty
                totalSales += r.subtotal
                y += rowH
            }
            ensureSpace(22f)
            val totH = 20f
            canvas.drawRect(MARGIN, y, contentRight, y + totH, totalBg)
            canvas.drawLine(MARGIN, y, contentRight, y, ruleThick)
            canvas.drawLine(MARGIN, y + totH, contentRight, y + totH, ruleThick)
            canvas.drawText("TOTAL PENJUALAN BARANG", MARGIN + 6f, y + 13.5f, cellLeftBold)
            canvas.drawText(Formatters.number(totalQty.toLong()), MARGIN + 412f, y + 13.5f, cellRightBold)
            canvas.drawText(Formatters.number(totalSales), contentRight - 6f, y + 13.5f, cellRightBold)
            y += totH
        }

        y += 18f

        // TABLE 3: RINCIAN ARUS KAS LAIN
        val cfHeaderDraw: () -> Unit = {
            canvas.drawText("III. RINCIAN ARUS KAS MASUK & KELUAR LAIN", MARGIN, y + 10f, sectionPaint)
            y += 16f
            val hH = 20f
            canvas.drawRect(MARGIN, y, contentRight, y + hH, headerBg)
            canvas.drawLine(MARGIN, y, contentRight, y, ruleThick)
            canvas.drawLine(MARGIN, y + hH, contentRight, y + hH, ruleThick)
            canvas.drawText("Tanggal", MARGIN + 6f, y + 13.5f, tableHeaderText)
            canvas.drawText("Jenis / Metode", MARGIN + 90f, y + 13.5f, tableHeaderText)
            canvas.drawText("Keterangan", MARGIN + 200f, y + 13.5f, tableHeaderText)
            canvas.drawText("Nominal (Rp)", contentRight - 6f, y + 13.5f, tableHeaderRight)
            y += hH
        }

        ensureSpace(50f)
        cfHeaderDraw()

        if (cashFlows.isEmpty()) {
            canvas.drawText("Tidak ada catatan arus kas lain pada periode ini.", MARGIN + 6f, y + 12f, subtitlePaint)
            y += 18f
        } else {
            var netCashFlow = 0L
            cashFlows.forEachIndexed { idx, c ->
                val rowH = 16.5f
                ensureSpace(rowH + 22f, onNewPage = cfHeaderDraw)
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, contentRight, y + rowH, zebraBg)
                }
                val isMasuk = c.jenisTransaksi.equals("Masuk", true)
                val signedNominal = if (isMasuk) c.nominal else -c.nominal
                netCashFlow += signedNominal

                canvas.drawText("${c.tanggal} ${c.waktu}", MARGIN + 6f, y + 12f, cellLeft)
                canvas.drawText("${c.jenisTransaksi} (${c.metode})".take(18), MARGIN + 90f, y + 12f, cellLeft)
                canvas.drawText(c.keterangan.take(36), MARGIN + 200f, y + 12f, cellLeft)
                canvas.drawText(Formatters.number(signedNominal), contentRight - 6f, y + 12f, cellRight)
                canvas.drawLine(MARGIN, y + rowH, contentRight, y + rowH, ruleThin)
                y += rowH
            }
            ensureSpace(22f)
            val totH = 20f
            canvas.drawRect(MARGIN, y, contentRight, y + totH, totalBg)
            canvas.drawLine(MARGIN, y, contentRight, y, ruleThick)
            canvas.drawLine(MARGIN, y + totH, contentRight, y + totH, ruleThick)
            canvas.drawText("NETTO ARUS KAS LAIN (${cashFlows.size} catatan)", MARGIN + 6f, y + 13.5f, cellLeftBold)
            canvas.drawText(Formatters.number(netCashFlow), contentRight - 6f, y + 13.5f, cellRightBold)
            y += totH
        }

        canvas.drawText(
            "Halaman $pageNum • Dicetak ${Formatters.todayDate()} ${Formatters.currentTime()} • Lebar konten ${contentWidth.toInt()}pt",
            MARGIN,
            PAGE_HEIGHT - 16f,
            subtitlePaint
        )
        doc.finishPage(page)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "Laporan_Keuangan_KasirKU_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        return file
        } finally {
            doc.close()
        }
    }

    /**
     * Export Label Harga/Barcode/QR presisi untuk kertas stiker Label Isi 10 (2 kolom x 5 baris = 10 label/halaman).
     * Teks rata tengah, nama produk max 2 baris dengan ellipsis agar tidak pernah terpotong.
     */
    fun exportBarcodeLabelsPdf(
        context: Context,
        products: List<Product>,
        isQrCode: Boolean
    ): File {
        val doc = PdfDocument()
        try {
            val perPage = 10 // Label Isi 10 (2 kolom x 5 baris)
            val allSlots = computeLabelIsi10Slots(products.size)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }
            val nameTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val pricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1D4ED8")
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
            }

            val chunks = products.chunked(perPage).ifEmpty { listOf(emptyList()) }
            chunks.forEachIndexed { pageIndex, pageItems ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas

                pageItems.forEachIndexed { idx, product ->
                    val slot = allSlots[pageIndex * perPage + idx]
                    val left = slot.left
                    val top = slot.top
                    val right = slot.right
                    val bottom = slot.bottom
                    val cellW = slot.width
                    val cx = slot.centerX

                    canvas.drawRoundRect(left, top, right, bottom, 8f, 8f, borderPaint)

                    val innerWidth = (cellW - 20f).toInt().coerceAtLeast(60)
                    val staticName = StaticLayout.Builder.obtain(
                        product.namaProduk,
                        0,
                        product.namaProduk.length,
                        nameTextPaint,
                        innerWidth
                    )
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setMaxLines(2)
                        .setEllipsize(TextUtils.TruncateAt.END)
                        .setIncludePad(false)
                        .build()

                    canvas.save()
                    val nameTop = top + 10f
                    canvas.translate(left + 10f, nameTop)
                    staticName.draw(canvas)
                    canvas.restore()

                    val code = product.kodeBarcode.ifBlank { product.id }
                    val bmp = if (isQrCode) {
                        BarcodeGenerator.generateQrBitmap(code, 220)
                    } else {
                        BarcodeGenerator.generateCode128Bitmap(code, 340, 96)
                    }

                    val codeSectionTop = nameTop + staticName.height + 6f
                    if (bmp != null) {
                        val dst = if (isQrCode) {
                            val qrSize = 68
                            val qrTop = codeSectionTop.toInt()
                            Rect(
                                (cx - qrSize / 2).toInt(),
                                qrTop,
                                (cx + qrSize / 2).toInt(),
                                qrTop + qrSize
                            )
                        } else {
                            val barW = (cellW - 36f).toInt().coerceAtMost(210)
                            val barH = 44
                            val barTop = (codeSectionTop + 10f).toInt()
                            Rect(
                                (cx - barW / 2).toInt(),
                                barTop,
                                (cx + barW / 2).toInt(),
                                barTop + barH
                            )
                        }
                        canvas.drawBitmap(bmp, null, dst, null)
                    }

                    canvas.drawText(code.take(24), cx, bottom - 23f, codePaint)
                    canvas.drawText(Formatters.rupiah(product.hargaJual), cx, bottom - 9f, pricePaint)
                }
                doc.finishPage(page)
            }

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val tag = if (isQrCode) "QR" else "Barcode"
            val file = File(dir, "Label_${tag}_Isi10_KasirKU_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            return file
        } finally {
            doc.close()
        }
    }

    fun exportWarehouseReportPdf(
        context: Context,
        storeName: String,
        summary: com.example.domain.model.WarehouseSummary,
        products: List<Product>,
        movements: List<com.example.domain.model.StockMovement>
    ): File {
        val doc = PdfDocument()
        try {
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas
            var y = MARGIN
            val contentRight = PAGE_WIDTH - MARGIN

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.5f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E3A8A")
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 8.5f
            }
            val cellRight = Paint(cellLeft).apply { textAlign = Paint.Align.RIGHT }
            val cellBold = Paint(cellLeft).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            val cellRightBold = Paint(cellRight).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            val headerBg = Paint().apply { color = Color.parseColor("#E2E8F0") }
            val zebraBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
            val ruleThick = Paint().apply { color = Color.parseColor("#1E293B"); strokeWidth = 1.2f }
            val ruleThin = Paint().apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 0.6f }

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_HEIGHT - MARGIN - 16f) {
                    canvas.drawText("Halaman $pageNum • ${Formatters.todayDate()}", MARGIN, PAGE_HEIGHT - 16f, subtitlePaint)
                    doc.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    y = MARGIN
                }
            }

            canvas.drawText("${storeName.ifBlank { "KASIR KU" }.uppercase()} — LAPORAN GUDANG", MARGIN, y + 14f, titlePaint)
            y += 20f
            canvas.drawText("Dicetak: ${Formatters.todayDate()} ${Formatters.currentTime()}", MARGIN, y + 10f, subtitlePaint)
            y += 14f
            canvas.drawLine(MARGIN, y, contentRight, y, ruleThick)
            y += 12f

            canvas.drawText("I. IKHTISAR VALUASI ASET GUDANG", MARGIN, y + 10f, sectionPaint)
            y += 16f
            val kpis = listOf(
                "Total SKU / Total Unit" to "${summary.totalSku} SKU / ${Formatters.number(summary.totalUnit.toLong())} unit",
                "Total Nilai Modal (HPP)" to Formatters.rupiah(summary.totalAssetModal),
                "Potensi Nilai Jual" to Formatters.rupiah(summary.totalAssetJual),
                "Estimasi Potensi Laba" to Formatters.rupiah(summary.potentialProfit),
                "Stok Habis / Menipis (<=5)" to "${summary.outOfStockCount} habis / ${summary.lowStockCount} menipis"
            )
            kpis.forEachIndexed { idx, (label, value) ->
                val rowH = 17f
                if (idx % 2 == 1) canvas.drawRect(MARGIN, y, contentRight, y + rowH, zebraBg)
                canvas.drawText(label, MARGIN + 6f, y + 12f, cellLeft)
                canvas.drawText(value, contentRight - 6f, y + 12f, cellRightBold)
                canvas.drawLine(MARGIN, y + rowH, contentRight, y + rowH, ruleThin)
                y += rowH
            }

            y += 16f
            ensureSpace(44f)
            canvas.drawText("II. DAFTAR STOK PRODUK GUDANG (${products.size} SKU)", MARGIN, y + 10f, sectionPaint)
            y += 16f
            canvas.drawRect(MARGIN, y, contentRight, y + 18f, headerBg)
            canvas.drawText("Produk", MARGIN + 6f, y + 12f, cellBold)
            canvas.drawText("Kategori", MARGIN + 220f, y + 12f, cellBold)
            canvas.drawText("Stok", MARGIN + 345f, y + 12f, cellRightBold)
            canvas.drawText("HPP", MARGIN + 430f, y + 12f, cellRightBold)
            canvas.drawText("Nilai Modal", contentRight - 6f, y + 12f, cellRightBold)
            y += 18f

            products.forEachIndexed { idx, p ->
                ensureSpace(17f)
                if (idx % 2 == 1) canvas.drawRect(MARGIN, y, contentRight, y + 16f, zebraBg)
                canvas.drawText(p.namaProduk.take(34), MARGIN + 6f, y + 11.5f, cellLeft)
                canvas.drawText(p.kategori.take(16), MARGIN + 220f, y + 11.5f, cellLeft)
                canvas.drawText("${p.stok} ${p.satuan}".take(12), MARGIN + 345f, y + 11.5f, cellRight)
                canvas.drawText(Formatters.number(p.hargaBeli), MARGIN + 430f, y + 11.5f, cellRight)
                canvas.drawText(Formatters.number(p.hargaBeli * p.stok.coerceAtLeast(0)), contentRight - 6f, y + 11.5f, cellRight)
                canvas.drawLine(MARGIN, y + 16f, contentRight, y + 16f, ruleThin)
                y += 16f
            }

            if (movements.isNotEmpty()) {
                y += 16f
                ensureSpace(44f)
                canvas.drawText("III. MUTASI KARTU STOK TERKINI (${movements.take(50).size} entri)", MARGIN, y + 10f, sectionPaint)
                y += 16f
                canvas.drawRect(MARGIN, y, contentRight, y + 18f, headerBg)
                canvas.drawText("Tgl/Waktu", MARGIN + 6f, y + 12f, cellBold)
                canvas.drawText("Jenis", MARGIN + 95f, y + 12f, cellBold)
                canvas.drawText("Produk", MARGIN + 160f, y + 12f, cellBold)
                canvas.drawText("Delta", MARGIN + 365f, y + 12f, cellRightBold)
                canvas.drawText("Akhir", MARGIN + 415f, y + 12f, cellRightBold)
                canvas.drawText("Catatan", contentRight - 6f, y + 12f, cellRightBold)
                y += 18f

                movements.take(50).forEachIndexed { idx, m ->
                    ensureSpace(17f)
                    if (idx % 2 == 1) canvas.drawRect(MARGIN, y, contentRight, y + 16f, zebraBg)
                    val sign = if (m.qtyPerubahan > 0) "+${m.qtyPerubahan}" else "${m.qtyPerubahan}"
                    canvas.drawText("${m.tanggal} ${m.waktu}".take(16), MARGIN + 6f, y + 11.5f, cellLeft)
                    canvas.drawText(m.jenis.take(10), MARGIN + 95f, y + 11.5f, cellLeft)
                    canvas.drawText(m.namaProduk.take(28), MARGIN + 160f, y + 11.5f, cellLeft)
                    canvas.drawText(sign, MARGIN + 365f, y + 11.5f, cellRight)
                    canvas.drawText("${m.stokSesudah}", MARGIN + 415f, y + 11.5f, cellRight)
                    canvas.drawText(m.catatan.take(20), contentRight - 6f, y + 11.5f, cellRight)
                    canvas.drawLine(MARGIN, y + 16f, contentRight, y + 16f, ruleThin)
                    y += 16f
                }
            }

            canvas.drawText("Halaman $pageNum • Laporan Gudang Kasir KU", MARGIN, PAGE_HEIGHT - 16f, subtitlePaint)
            doc.finishPage(page)

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "Laporan_Gudang_KasirKU_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            return file
        } finally {
            doc.close()
        }
    }

    fun shareOrOpenFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }
}
