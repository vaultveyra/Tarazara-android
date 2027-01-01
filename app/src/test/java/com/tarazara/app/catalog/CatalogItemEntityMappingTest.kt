package com.tarazara.app.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogItemEntityMappingTest {
    @Test
    fun domainEntityRoundTripPreservesCatalogFields() {
        val original = CatalogItem(
            id = 42L,
            name = "دفتر حساب",
            type = CatalogItemType.STOCK_TRACKED,
            category = "لوازم اداری",
            sku = "OFF-042",
            barcode = "6260000000421",
            unit = "عدد",
            purchasePrice = 120_000L,
            salePrice = 150_000L,
            minimumStockAlert = 5L,
            isActive = true
        )

        assertEquals(original, original.toEntity().toDomain())
    }

    @Test
    fun serviceMappingRetainsNoInventoryThreshold() {
        val original = CatalogItem(
            id = 43L,
            name = "خدمات نصب",
            type = CatalogItemType.SERVICE,
            category = "خدمات",
            sku = "",
            barcode = "",
            unit = "ساعت",
            purchasePrice = null,
            salePrice = 900_000L,
            minimumStockAlert = null,
            isActive = true
        )

        val entity = original.toEntity()

        assertEquals("SERVICE", entity.type)
        assertEquals(null, entity.minimumStockAlert)
        assertEquals(original, entity.toDomain())
    }
}
