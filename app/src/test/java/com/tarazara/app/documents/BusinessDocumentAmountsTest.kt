package com.tarazara.app.documents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class BusinessDocumentAmountsTest {
    @Test
    fun calculatesFractionalQuantityExactly() {
        val amount = calculateDocumentLineAmountExact(1_250_000L, 400L)
        assertEquals(0, BigDecimal("500").compareTo(requireNotNull(amount)))
    }

    @Test
    fun sumsMultipleInvoiceLinesWithoutFloatingPointDrift() {
        val total = calculateDocumentTotalExact(
            listOf(
                1_500_000L to 100L,
                2_000_000L to 75L,
                250_000L to 80L
            )
        )
        assertEquals(0, BigDecimal("320").compareTo(requireNotNull(total)))
    }

    @Test
    fun rejectsEmptyOrInvalidAmounts() {
        assertNull(calculateDocumentTotalExact(emptyList()))
        assertNull(calculateDocumentLineAmountExact(0L, 10L))
        assertNull(calculateDocumentLineAmountExact(1_000_000L, -1L))
        assertNull(calculateDocumentTotalExact(listOf(1_000_000L to 10L, 0L to 20L)))
    }
}
