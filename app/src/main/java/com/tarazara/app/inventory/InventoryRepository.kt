package com.tarazara.app.inventory

import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.data.TarazaraDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface InventoryRepositoryContract {
    fun observeStockTrackedItems(): Flow<List<CatalogItemEntity>>
    fun observeStockMicros(itemId: Long): Flow<Long>
    fun observeMovements(itemId: Long): Flow<List<InventoryMovementEntity>>
    fun observeReversedMovementIds(itemId: Long): Flow<List<Long>>
    suspend fun recordMovement(movement: InventoryMovementEntity): InventoryMovementSaveResult
    suspend fun reverseMovement(
        originalMovementId: Long,
        reversalId: Long,
        occurredAtEpochMillis: Long,
        note: String
    ): InventoryMovementReverseResult
}

class InventoryRepository(
    private val database: TarazaraDatabase
) : InventoryRepositoryContract {
    override fun observeStockTrackedItems(): Flow<List<CatalogItemEntity>> =
        database.catalogItemDao().observeAll().map { rows ->
            rows.filter { it.type == "STOCK_TRACKED" }
        }

    override fun observeStockMicros(itemId: Long) =
        database.inventoryMovementDao().observeStockMicros(itemId)

    override fun observeMovements(itemId: Long) =
        database.inventoryMovementDao().observeMovements(itemId)

    override fun observeReversedMovementIds(itemId: Long) =
        database.inventoryMovementDao().observeReversedMovementIds(itemId)

    override suspend fun recordMovement(movement: InventoryMovementEntity) =
        database.inventoryMovementDao().recordMovement(movement)

    override suspend fun reverseMovement(
        originalMovementId: Long,
        reversalId: Long,
        occurredAtEpochMillis: Long,
        note: String
    ) = database.inventoryMovementDao().reverseMovement(
        originalMovementId, reversalId, occurredAtEpochMillis, note
    )
}
