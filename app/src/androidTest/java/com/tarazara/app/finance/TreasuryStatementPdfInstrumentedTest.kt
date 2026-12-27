package com.tarazara.app.finance

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TreasuryStatementPdfInstrumentedTest {

    @Test
    fun generatedPersianStatementIsValidAndPaginates() {
        val row = TreasuryStatementExportRow(
            date = "2026/12/27 10:30",
            type = "دریافت از مشتری",
            counterparty = "شرکت نمونه",
            reference = "فاکتور فروش ۱۲۳",
            note = "شرح تراکنش آزمایشی",
            amount = "+125000",
            reversalLabel = ""
        )
        val data = TreasuryStatementExportData(
            title = "دفتر تفصیلی خزانه",
            isRtl = true,
            accountLabel = "حساب",
            accountName = "صندوق اصلی",
            currencyCode = "IRR",
            periodLabel = "تمام سوابق",
            openingLabel = "مانده ابتدای دوره",
            openingBalance = "100000",
            inflowsLabel = "جمع ورودی",
            inflows = "10000000",
            outflowsLabel = "جمع خروجی",
            outflows = "5000000",
            closingLabel = "مانده انتهای دوره",
            closingBalance = "5100000",
            dateHeader = "تاریخ",
            typeHeader = "نوع گردش",
            counterpartyHeader = "طرف حساب",
            referenceHeader = "مرجع",
            noteHeader = "شرح",
            amountHeader = "مبلغ",
            reversalLabel = "برگشت",
            entries = List(100) { row.copy(reference = "فاکتور فروش ${it + 1}") }
        )

        val pdf = buildTreasuryStatementPdf(data)
        assertTrue(pdf.size > 1000)
        assertTrue(pdf.copyOfRange(0, 4).contentEquals("%PDF".toByteArray(Charsets.US_ASCII)))

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File(context.cacheDir, "treasury-statement-test.pdf")
        file.writeBytes(pdf)
        try {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val renderer = PdfRenderer(descriptor)
                try {
                    assertTrue("Expected a multipage statement", renderer.pageCount >= 2)
                    val page = renderer.openPage(0)
                    try {
                        assertEquals(595, page.width)
                        assertEquals(842, page.height)
                    } finally {
                        page.close()
                    }
                } finally {
                    renderer.close()
                }
            } finally {
                descriptor.close()
            }
        } finally {
            file.delete()
        }
    }
}
