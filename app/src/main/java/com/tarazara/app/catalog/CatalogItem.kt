package com.tarazara.app.catalog

enum class CatalogItemType {
    STOCK_TRACKED,
    NON_STOCK,
    SERVICE
}

/**
 * Current stock is intentionally not stored in the catalog record.
 * It must be derived from traceable inventory movements.
 * Prices are whole values in the business-selected base currency unit.
 */
data class CatalogItem(
    val id: Long,
    val name: String,
    val type: CatalogItemType,
    val category: String,
    val sku: String,
    val barcode: String,
    val unit: String,
    val purchasePrice: Long?,
    val salePrice: Long,
    val minimumStockAlert: Long?,
    val isActive: Boolean
)

data class CatalogItemDraft(
    val name: String,
    val type: CatalogItemType,
    val purchasePrice: Long? = null,
    val salePrice: Long? = null,
    val minimumStockAlert: Long? = null
)

enum class CatalogValidationError {
    NAME_REQUIRED,
    SALE_PRICE_REQUIRED,
    SALE_PRICE_INVALID,
    PURCHASE_PRICE_INVALID,
    MINIMUM_STOCK_INVALID,
    INVENTORY_THRESHOLD_NOT_ALLOWED
}

fun validateCatalogItemDraft(draft: CatalogItemDraft): Set<CatalogValidationError> {
    val errors = linkedSetOf<CatalogValidationError>()
    if (draft.name.isBlank()) errors += CatalogValidationError.NAME_REQUIRED
    if (draft.salePrice == null) errors += CatalogValidationError.SALE_PRICE_REQUIRED
    else if (draft.salePrice < 0L) errors += CatalogValidationError.SALE_PRICE_INVALID
    if (draft.purchasePrice != null && draft.purchasePrice < 0L) {
        errors += CatalogValidationError.PURCHASE_PRICE_INVALID
    }
    if (draft.minimumStockAlert != null && draft.minimumStockAlert < 0L) {
        errors += CatalogValidationError.MINIMUM_STOCK_INVALID
    }
    if (draft.type != CatalogItemType.STOCK_TRACKED && draft.minimumStockAlert != null) {
        errors += CatalogValidationError.INVENTORY_THRESHOLD_NOT_ALLOWED
    }
    return errors
}


/**
 * Returns a new catalog list with the same ID replaced, or the new item
 * prepended when its ID does not yet exist.
 */
fun upsertCatalogItem(items: List<CatalogItem>, item: CatalogItem): List<CatalogItem> {
    val index = items.indexOfFirst { it.id == item.id }
    return if (index < 0) {
        listOf(item) + items
    } else {
        items.toMutableList().also { it[index] = item }
    }
}
