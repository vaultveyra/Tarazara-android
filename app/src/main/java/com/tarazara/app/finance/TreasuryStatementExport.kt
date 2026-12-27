package com.tarazara.app.finance

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.ByteArrayOutputStream

data class TreasuryStatementExportRow(
    val date: String,
    val type: String,
    val counterparty: String,
    val reference: String,
    val note: String,
    val amount: String,
    val reversalLabel: String
)

data class TreasuryStatementExportData(
    val title: String,
    val isRtl: Boolean,
    val accountLabel: String,
    val accountName: String,
    val currencyCode: String,
    val periodLabel: String,
    val openingLabel: String,
    val openingBalance: String,
    val inflowsLabel: String,
    val inflows: String,
    val outflowsLabel: String,
    val outflows: String,
    val closingLabel: String,
    val closingBalance: String,
    val dateHeader: String,
    val typeHeader: String,
    val counterpartyHeader: String,
    val referenceHeader: String,
    val noteHeader: String,
    val amountHeader: String,
    val reversalLabel: String,
    val entries: List<TreasuryStatementExportRow>
)

fun buildTreasuryStatementCsv(data: TreasuryStatementExportData): ByteArray {
    fun cell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
    val rows = buildList {
        add(listOf(data.title, data.accountLabel, data.accountName, data.currencyCode).joinToString(",") { cell(it) })
        add(listOf(data.periodLabel).joinToString(",") { cell(it) })
        add(listOf(data.openingLabel, data.openingBalance, data.inflowsLabel, data.inflows,
            data.outflowsLabel, data.outflows, data.closingLabel, data.closingBalance).joinToString(",") { cell(it) })
        add(listOf(data.dateHeader, data.typeHeader, data.counterpartyHeader, data.referenceHeader,
            data.noteHeader, data.amountHeader, data.reversalLabel).joinToString(",") { cell(it) })
        data.entries.forEach { row ->
            add(listOf(row.date, row.type, row.counterparty, row.reference, row.note, row.amount,
                if (row.reversalLabel.isBlank()) "" else row.reversalLabel).joinToString(",") { cell(it) })
        }
    }
    return ("\uFEFF" + rows.joinToString("\r\n")).toByteArray(Charsets.UTF_8)
}

fun buildTreasuryStatementPdf(data: TreasuryStatementExportData): ByteArray {
    val document = PdfDocument()
    val output = ByteArrayOutputStream()
    val pageWidth = 595
    val pageHeight = 842
    val margin = 36f
    val contentWidth = (pageWidth - margin * 2).toInt()
    var pageNumber = 0
    var page: PdfDocument.Page? = null
    var canvas: Canvas? = null
    var cursorY = margin

    fun startPage() {
        pageNumber += 1
        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        canvas = page!!.canvas
        cursorY = margin
    }

    fun finishPage() {
        page?.let(document::finishPage)
        page = null
        canvas = null
    }

    fun paragraph(text: String, size: Float = 11f, bold: Boolean = false, gap: Float = 7f) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = size
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (data.isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(0f, 1.15f)
            .build()
        if (page == null) startPage()
        if (cursorY + layout.height > pageHeight - margin) {
            finishPage()
            startPage()
        }
        canvas!!.save()
        canvas!!.translate(margin, cursorY)
        layout.draw(canvas!!)
        canvas!!.restore()
        cursorY += layout.height + gap
    }

    try {
        paragraph(data.title, size = 20f, bold = true, gap = 14f)
        paragraph("${data.accountLabel}: ${data.accountName} · ${data.currencyCode}", size = 13f, bold = true)
        paragraph(data.periodLabel, size = 11f, gap = 12f)
        paragraph("${data.openingLabel}: ${data.openingBalance}")
        paragraph("${data.inflowsLabel}: ${data.inflows}")
        paragraph("${data.outflowsLabel}: ${data.outflows}")
        paragraph("${data.closingLabel}: ${data.closingBalance}", size = 13f, bold = true, gap = 14f)
        paragraph("────────────────────────────────────────", size = 10f, gap = 8f)
        data.entries.forEachIndexed { index, row ->
            val reversal = if (row.reversalLabel.isBlank()) "" else " · ${row.reversalLabel}"
            paragraph("${index + 1}. ${row.type} · ${row.amount} · ${row.date}$reversal", size = 11f, bold = true, gap = 3f)
            if (row.counterparty.isNotBlank()) paragraph("${data.counterpartyHeader}: ${row.counterparty}", size = 9f, gap = 2f)
            if (row.reference.isNotBlank()) paragraph("${data.referenceHeader}: ${row.reference}", size = 9f, gap = 2f)
            if (row.note.isNotBlank()) paragraph("${data.noteHeader}: ${row.note}", size = 9f, gap = 7f)
        }
        if (data.entries.isEmpty()) paragraph("—", size = 11f)
        finishPage()
        document.writeTo(output)
        return output.toByteArray()
    } finally {
        finishPage()
        document.close()
        output.close()
    }
}
