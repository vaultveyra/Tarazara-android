package com.tarazara.app.inventory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.catalog.CatalogItemType
import kotlinx.coroutines.flow.Flow

enum class InventoryMovementSaveResult { SAVED, ITEM_NOT_FOUND, ITEM_NOT_STOCK_TRACKED, INVALID_QUANTITY, NEGATIVE_STOCK, DUPLICATE_OPENING, INVALID_REVERSAL_REQUEST }
enum class InventoryMovementReverseResult { SAVED, MOVEMENT_NOT_FOUND, ITEM_NOT_STOCK_TRACKED, ALREADY_REVERSED, CANNOT_REVERSE_REVERSAL, NEGATIVE_STOCK, INVALID_REVERSAL_REQUEST, DUPLICATE_ID }

@Dao
interface InventoryMovementDao {
    @Query("SELECT COALESCE(SUM(CASE WHEN reversal_of_movement_id IS NOT NULL THEN CASE WHEN movement_type IN ('OPENING_IN','PURCHASE_IN','CUSTOMER_RETURN_IN','ADJUSTMENT_IN') THEN -quantity_micros ELSE quantity_micros END ELSE CASE WHEN movement_type IN ('OPENING_IN','PURCHASE_IN','CUSTOMER_RETURN_IN','ADJUSTMENT_IN') THEN quantity_micros ELSE -quantity_micros END END), 0) FROM inventory_movements WHERE catalog_item_id = :itemId")
    fun observeStockMicros(itemId: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(CASE WHEN reversal_of_movement_id IS NOT NULL THEN CASE WHEN movement_type IN ('OPENING_IN','PURCHASE_IN','CUSTOMER_RETURN_IN','ADJUSTMENT_IN') THEN -quantity_micros ELSE quantity_micros END ELSE CASE WHEN movement_type IN ('OPENING_IN','PURCHASE_IN','CUSTOMER_RETURN_IN','ADJUSTMENT_IN') THEN quantity_micros ELSE -quantity_micros END END), 0) FROM inventory_movements WHERE catalog_item_id = :itemId")
    suspend fun getStockMicros(itemId: Long): Long

    @Query("SELECT * FROM inventory_movements WHERE catalog_item_id = :itemId ORDER BY occurred_at_epoch_millis DESC, id DESC")
    fun observeMovements(itemId: Long): Flow<List<InventoryMovementEntity>>

    @Query("SELECT * FROM catalog_items WHERE id = :itemId LIMIT 1")
    suspend fun findCatalogItem(itemId: Long): CatalogItemEntity?

    @Query("SELECT * FROM inventory_movements WHERE id = :movementId LIMIT 1")
    suspend fun findMovement(movementId: Long): InventoryMovementEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM inventory_movements WHERE reversal_of_movement_id = :movementId)")
    suspend fun hasReversal(movementId: Long): Boolean

    @Query("SELECT COALESCE(reversal_of_movement_id, 0) FROM inventory_movements WHERE catalog_item_id = :itemId AND reversal_of_movement_id IS NOT NULL")
    fun observeReversedMovementIds(itemId: Long): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM inventory_movements opening WHERE opening.catalog_item_id = :itemId AND opening.movement_type = 'OPENING_IN' AND opening.reversal_of_movement_id IS NULL AND NOT EXISTS(SELECT 1 FROM inventory_movements reversal WHERE reversal.reversal_of_movement_id = opening.id))")
    suspend fun hasUnreversedOpeningMovement(itemId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMovement(movement: InventoryMovementEntity)

    /** Posted movements are append-only and stock validation is atomic. */
    @Transaction
    suspend fun recordMovement(movement: InventoryMovementEntity): InventoryMovementSaveResult {
        if (movement.reversalOfMovementId != null) return InventoryMovementSaveResult.INVALID_REVERSAL_REQUEST
        if (movement.quantityMicros <= 0L) return InventoryMovementSaveResult.INVALID_QUANTITY
        val item = findCatalogItem(movement.catalogItemId) ?: return InventoryMovementSaveResult.ITEM_NOT_FOUND
        if (item.type != CatalogItemType.STOCK_TRACKED.name) return InventoryMovementSaveResult.ITEM_NOT_STOCK_TRACKED
        val type = runCatching { InventoryMovementType.valueOf(movement.movementType) }.getOrNull()
            ?: return InventoryMovementSaveResult.INVALID_REVERSAL_REQUEST
        if (type == InventoryMovementType.OPENING_IN && hasUnreversedOpeningMovement(movement.catalogItemId)) {
            return InventoryMovementSaveResult.DUPLICATE_OPENING
        }
        val next = runCatching { Math.addExact(getStockMicros(movement.catalogItemId), type.signedQuantity(movement.quantityMicros)) }
            .getOrNull() ?: return InventoryMovementSaveResult.NEGATIVE_STOCK
        if (next < 0L) return InventoryMovementSaveResult.NEGATIVE_STOCK
        insertMovement(movement)
        return InventoryMovementSaveResult.SAVED
    }

    /** Reversal keeps the original type and appends the opposite effect; the original row is never edited/deleted. */
    @Transaction
    suspend fun reverseMovement(
        originalMovementId: Long,
        reversalId: Long,
        occurredAtEpochMillis: Long,
        note: String,
        createdBy: String? = null
    ): InventoryMovementReverseResult {
        val original = findMovement(originalMovementId) ?: return InventoryMovementReverseResult.MOVEMENT_NOT_FOUND
        if (original.reversalOfMovementId != null) return InventoryMovementReverseResult.CANNOT_REVERSE_REVERSAL
        if (reversalId <= 0L || occurredAtEpochMillis <= 0L) {
            return InventoryMovementReverseResult.INVALID_REVERSAL_REQUEST
        }
        if (findMovement(reversalId) != null) return InventoryMovementReverseResult.DUPLICATE_ID
        if (hasReversal(originalMovementId)) return InventoryMovementReverseResult.ALREADY_REVERSED
        val item = findCatalogItem(original.catalogItemId) ?: return InventoryMovementReverseResult.MOVEMENT_NOT_FOUND
        if (item.type != CatalogItemType.STOCK_TRACKED.name) return InventoryMovementReverseResult.ITEM_NOT_STOCK_TRACKED
        val type = runCatching { InventoryMovementType.valueOf(original.movementType) }.getOrNull()
            ?: return InventoryMovementReverseResult.MOVEMENT_NOT_FOUND
        val reversalDelta = runCatching {
            Math.negateExact(type.signedQuantity(original.quantityMicros))
        }.getOrNull() ?: return InventoryMovementReverseResult.NEGATIVE_STOCK
        val next = runCatching { Math.addExact(getStockMicros(original.catalogItemId), reversalDelta) }
            .getOrNull() ?: return InventoryMovementReverseResult.NEGATIVE_STOCK
        if (next < 0L) return InventoryMovementReverseResult.NEGATIVE_STOCK
        insertMovement(
            InventoryMovementEntity(
                id = reversalId,
                catalogItemId = original.catalogItemId,
                movementType = original.movementType,
                quantityMicros = original.quantityMicros,
                occurredAtEpochMillis = occurredAtEpochMillis,
                sourceDocumentType = original.sourceDocumentType,
                sourceDocumentId = original.sourceDocumentId,
                note = note,
                createdBy = createdBy,
                reversalOfMovementId = original.id
            )
        )
        return InventoryMovementReverseResult.SAVED
    }
}
