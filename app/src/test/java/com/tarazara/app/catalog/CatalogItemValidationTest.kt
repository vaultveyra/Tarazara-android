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
