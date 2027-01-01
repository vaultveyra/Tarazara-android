package com.tarazara.app.finance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreasuryStatementExportTest {
    private fun sample() = TreasuryStatementExportData(
        title = "دفتر حساب",
        isRtl = true,
        accountLabel = "حساب",
        accountName = "بانک مرکزی",
        currencyCode = "IRR",
        periodLabel = "همه تاریخ‌ها",
        openingLabel = "مانده ابتدای دوره",
        openingBalance = "100",
        inflowsLabel = "ورودی",
        inflows = "50",
        outflowsLabel = "خروجی",
        outflows = "20",
        closingLabel = "مانده انتهای دوره",
        closingBalance = "130",
        dateHeader = "تاریخ",
        typeHeader = "نوع",
        counterpartyHeader = "طرف حساب",
        referenceHeader = "مرجع",
        noteHeader = "شرح",
        amountHeader = "مبلغ",
        reversalLabel = "برگشت",
        entries = listOf(TreasuryStatementExportRow(
            date = "2026-12-27", type = "دریافت",
            counterparty = "شرکت، نمونه", reference = "فاکتور \"A\"",
            note = "شرح، با ویرگول", amount = "+50", reversalLabel = ""
        ))
    )

    @Test
    fun csvIncludesUtf8BomAndEscapesQuotesAndCommas() {
        val csv = buildTreasuryStatementCsv(sample()).toString(Charsets.UTF_8)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"شرکت، نمونه\""))
        assertTrue(csv.contains("\"فاکتور \"\"A\"\"\""))
        assertTrue(csv.contains("\"شرح، با ویرگول\""))
    }

    @Test
    fun csvIncludesSummaryAndTransactionRows() {
        val csv = buildTreasuryStatementCsv(sample()).toString(Charsets.UTF_8)
        assertTrue(csv.contains("مانده"))
        assertTrue(csv.contains("2026-12-27"))
        assertTrue(csv.contains("+50"))
        assertFalse(csv.contains("null"))
    }
}
