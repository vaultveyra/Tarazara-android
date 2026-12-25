package com.tarazara.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InventoryQuantityParsingTest {
    @Test fun parsesWholeAndFractionalQuantities() {
        assertEquals(2_000_000L, parseQuantityMicrosOrNull("2"))
        assertEquals(1_250_000L, parseQuantityMicrosOrNull("1.25"))
        assertEquals(1_250_000L, parseQuantityMicrosOrNull("۱٫۲۵"))
        assertEquals(1_250_000L, parseQuantityMicrosOrNull("١٫٢٥"))
    }

    @Test fun rejectsZeroNegativeAndMoreThanSixDecimals() {
        assertNull(parseQuantityMicrosOrNull("0"))
        assertNull(parseQuantityMicrosOrNull("-1"))
        assertNull(parseQuantityMicrosOrNull("1.1234567"))
        assertNull(parseQuantityMicrosOrNull("abc"))
    }
}
