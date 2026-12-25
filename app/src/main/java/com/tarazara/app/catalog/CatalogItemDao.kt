package com.tarazara.app.catalog

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogItemDao {
    @Query("SELECT * FROM catalog_items ORDER BY id DESC")
    fun observeAll(): Flow<List<CatalogItemEntity>>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM catalog_items " +
            "WHERE sku = :sku COLLATE NOCASE AND id != :itemId)"
    )
    suspend fun hasSku(sku: String, itemId: Long): Boolean

    @Query(
        "SELECT EXISTS(SELECT 1 FROM catalog_items " +
            "WHERE barcode = :barcode COLLATE NOCASE AND id != :itemId)"
    )
    suspend fun hasBarcode(barcode: String, itemId: Long): Boolean

    @Upsert
    suspend fun upsert(item: CatalogItemEntity)

    /**
     * Checks both optional identifiers and writes the item in one Room
     * transaction. The current record ID is excluded for edit operations.
     */
    @Transaction
    suspend fun upsertIfCodesAvailable(item: CatalogItemEntity): CatalogSaveResult {
        val duplicateSku = item.sku.isNotBlank() && hasSku(item.sku, item.id)
        val duplicateBarcode = item.barcode.isNotBlank() && hasBarcode(item.barcode, item.id)
        val result = catalogSaveResult(duplicateSku, duplicateBarcode)
        if (result == CatalogSaveResult.SAVED) upsert(item)
        return result
    }
}
