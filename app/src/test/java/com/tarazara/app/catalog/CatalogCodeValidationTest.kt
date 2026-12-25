package com.tarazara.app.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogCodeValidationTest {
    @Test
    fun trimsAndUppercasesSkuForCaseInsensitiveMatching() {
        assertEquals("AB-120", normalizeCatalogSku("  ab-120  "))
    }

    @Test
    fun trimsBarcodeWithoutChangingItsDigits() {
        assertEquals("۰۰۱۲۳۴۵۶", normalizeCatalogBarcode(" ۰۰۱۲۳۴۵۶ "))
    }

    @Test
    fun blankIdentifiersRemainBlankAndAreNotDuplicates() {
        assertEquals("", normalizeCatalogSku("   "))
        assertEquals("", normalizeCatalogBarcode(" "))
        assertEquals(CatalogSaveResult.SAVED, catalogSaveResult(false, false))
    }

    @Test
    fun reportsSkuDuplicateIndependently() {
        assertEquals(
            CatalogSaveResult.DUPLICATE_SKU,
            catalogSaveResult(hasDuplicateSku = true, hasDuplicateBarcode = false)
        )
    }

    @Test
    fun reportsBarcodeDuplicateIndependently() {
        assertEquals(
            CatalogSaveResult.DUPLICATE_BARCODE,
            catalogSaveResult(hasDuplicateSku = false, hasDuplicateBarcode = true)
        )
    }

    @Test
    fun reportsBothDuplicateIdentifiers() {
        assertEquals(
            CatalogSaveResult.DUPLICATE_SKU_AND_BARCODE,
            catalogSaveResult(hasDuplicateSku = true, hasDuplicateBarcode = true)
        )
    }
}
