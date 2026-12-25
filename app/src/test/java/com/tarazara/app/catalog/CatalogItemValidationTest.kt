package com.tarazara.app.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogItemValidationTest {
    @Test
    fun requiresNameAndSalePrice() {
        val errors = validateCatalogItemDraft(
            CatalogItemDraft(name = "", type = CatalogItemType.SERVICE)
        )
        assertTrue(CatalogValidationError.NAME_REQUIRED in errors)
        assertTrue(CatalogValidationError.SALE_PRICE_REQUIRED in errors)
    }

    @Test
    fun acceptsStockTrackedItemWithMinimumThreshold() {
        val errors = validateCatalogItemDraft(
            CatalogItemDraft(
                name = "دفتر",
                type = CatalogItemType.STOCK_TRACKED,
                salePrice = 120_000L,
                minimumStockAlert = 5L
            )
        )
        assertTrue(errors.isEmpty())
    }

    @Test
    fun rejectsInventoryThresholdForServiceAndNonStockItem() {
        listOf(CatalogItemType.SERVICE, CatalogItemType.NON_STOCK).forEach { type ->
            val errors = validateCatalogItemDraft(
                CatalogItemDraft(
                    name = "قلم",
                    type = type,
                    salePrice = 10_000L,
                    minimumStockAlert = 2L
                )
            )
            assertEquals(
                setOf(CatalogValidationError.INVENTORY_THRESHOLD_NOT_ALLOWED),
                errors
            )
        }
    }

    @Test
    fun editingReplacesExistingItemWithoutCreatingDuplicate() {
        val original = CatalogItem(
            id = 7L, name = "دفتر", type = CatalogItemType.STOCK_TRACKED,
            category = "", sku = "", barcode = "", unit = "عدد",
            purchasePrice = 50L, salePrice = 100L, minimumStockAlert = 2L,
            isActive = true
        )
        val edited = original.copy(name = "دفتر یادداشت", salePrice = 120L)
        val result = upsertCatalogItem(listOf(original), edited)

        assertEquals(1, result.size)
        assertEquals("دفتر یادداشت", result.single().name)
        assertEquals(120L, result.single().salePrice)
    }

    @Test
    fun addingNewItemPrependsItToCatalog() {
        val original = CatalogItem(
            id = 7L, name = "دفتر", type = CatalogItemType.STOCK_TRACKED,
            category = "", sku = "", barcode = "", unit = "عدد",
            purchasePrice = null, salePrice = 100L, minimumStockAlert = null,
            isActive = true
        )
        val added = original.copy(id = 8L, name = "مداد")
        val result = upsertCatalogItem(listOf(original), added)

        assertEquals(2, result.size)
        assertEquals(8L, result.first().id)
    }

    @Test
    fun rejectsNegativeAmounts() {
        val errors = validateCatalogItemDraft(
            CatalogItemDraft(
                name = "کالا",
                type = CatalogItemType.NON_STOCK,
                purchasePrice = -1L,
                salePrice = -2L
            )
        )
        assertTrue(CatalogValidationError.PURCHASE_PRICE_INVALID in errors)
        assertTrue(CatalogValidationError.SALE_PRICE_INVALID in errors)
    }
}
