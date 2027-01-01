package com.tarazara.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountInputTest {

    @Test
    fun normalizesAsciiPersianAndArabicIndicDigits() {
        assertEquals(
            "123456",
            normalizeAmountInput("۱۲۳ ٤٥٦")
        )
    }

    @Test
    fun removesGroupingSeparatorsAndOtherNonDigits() {
        assertEquals(
            "1234567",
            normalizeAmountInput("1,234٬567 تومان")
        )
    }

    @Test
    fun limitsInputLength() {
        assertEquals("1234", normalizeAmountInput("123456", maxDigits = 4))
    }

    @Test
    fun localizesDigitsWithoutChangingLength() {
        assertEquals("۱۲۳۴۵", localizeAmountDigits("12345", usePersianDigits = true))
        assertEquals("12345", localizeAmountDigits("12345", usePersianDigits = false))
    }

    @Test
    fun parsesWholeAmountsAndRejectsOverflowOrInvalidInput() {
        assertEquals(123456L, parseWholeAmountOrNull("123456"))
        assertNull(parseWholeAmountOrNull(""))
        assertNull(parseWholeAmountOrNull("12.5"))
        assertNull(parseWholeAmountOrNull("999999999999999999999999999"))
    }
}
