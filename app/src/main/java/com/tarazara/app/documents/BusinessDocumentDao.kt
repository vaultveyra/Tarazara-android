package com.tarazara.app.documents

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Embedded
import androidx.room.Relation
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.catalog.CatalogItemType
import com.tarazara.app.inventory.InventoryMovementEntity
import com.tarazara.app.inventory.InventoryMovementType
import java.util.Locale
import java.util.UUID

enum class BusinessDocumentCreateResult {
    SAVED, INVALID_DOCUMENT, EMPTY_DOCUMENT, INVALID_LINE, ITEM_NOT_FOUND, DUPLICATE_NUMBER, CONTACT_NOT_FOUND, CONTACT_ROLE_MISMATCH
}

enum class BusinessDocumentPostResult {
    POSTED, NOT_FOUND, ALREADY_POSTED, EMPTY_DOCUMENT, INVALID_LINE,
    ITEM_NOT_FOUND, INSUFFICIENT_STOCK, STOCK_OVERFLOW
}

data class BusinessDocumentWithLines(
    @Embedded val document: BusinessDocumentEntity,
    @Relation(parentColumn = "id", entityColumn = "document_id")
    val lines: List<BusinessDocumentLineEntity>
)

@Dao
interface BusinessDocumentDao {
    @Query("SELECT * FROM business_documents ORDER BY created_at_epoch_millis DESC, id DESC")
    fun observeDocuments(): Flow<List<BusinessDocumentEntity>>

    @Transaction
    @Query("SELECT * FROM business_documents ORDER BY created_at_epoch_millis DESC, id DESC")
    fun observeDocumentsWithLines(): Flow<List<BusinessDocumentWithLines>>

    @Query("SELECT * FROM business_documents WHERE id = :documentId LIMIT 1")
    suspend fun findDocument(documentId: Long): BusinessDocumentEntity?

    @Query("SELECT * FROM business_document_lines WHERE document_id = :documentId ORDER BY id")
    suspend fun findLines(documentId: Long): List<BusinessDocumentLineEntity>

    @Query("SELECT * FROM catalog_items WHERE id = :itemId LIMIT 1")
    suspend fun findCatalogItem(itemId: Long): CatalogItemEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM business_documents WHERE document_type = :type AND document_number = :number)")
    suspend fun hasDocumentNumber(type: String, number: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM contacts WHERE id = :contactId)")
    suspend fun contactExists(contactId: Long): Boolean

    @Query("SELECT display_name FROM contacts WHERE id = :contactId LIMIT 1")
    suspend fun findContactDisplayName(contactId: Long): String?

    @Query("SELECT EXISTS(SELECT 1 FROM contact_roles WHERE contact_id = :contactId AND role = :role)")
    suspend fun contactHasRole(contactId: Long, role: String): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocument(document: BusinessDocumentEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLines(lines: List<BusinessDocumentLineEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInventoryMovements(movements: List<InventoryMovementEntity>)

    @Query("UPDATE business_documents SET status = 'POSTED', posted_at_epoch_millis = :postedAt WHERE id = :documentId AND status = 'DRAFT'")
    suspend fun markPosted(documentId: Long, postedAt: Long): Int

    @Query(
        "SELECT COALESCE(SUM(CASE " +
            "WHEN reversal_of_movement_id IS NOT NULL THEN " +
            "CASE WHEN movement_type IN ('OPENING_IN','PURCHASE_IN','CUSTOMER_RETURN_IN','ADJUSTMENT_IN') THEN -quantity_micros ELSE quantity_micros END " +
            "ELSE CASE WHEN movement_type IN ('OPENING_IN','PURCHASE_IN','CUSTOMER_RETURN_IN','ADJUSTMENT_IN') THEN quantity_micros ELSE -quantity_micros END " +
            "END), 0) FROM inventory_movements WHERE catalog_item_id = :itemId"
    )
    suspend fun getStockMicrosForPosting(itemId: Long): Long

    /** Inserts the draft header and its immutable-at-posting line snapshots atomically. */
    @Transaction
    suspend fun createDraft(
        document: BusinessDocumentEntity,
        lines: List<BusinessDocumentLineEntity>
    ): BusinessDocumentCreateResult {
        val type = runCatching { BusinessDocumentType.valueOf(document.documentType) }.getOrNull()
            ?: return BusinessDocumentCreateResult.INVALID_DOCUMENT
        if (
            document.status != BusinessDocumentStatus.DRAFT.name ||
            document.documentNumber.isBlank() ||
            document.currencyCode.isBlank() ||
            document.createdAtEpochMillis <= 0L
        ) return BusinessDocumentCreateResult.INVALID_DOCUMENT
        if (lines.isEmpty()) return BusinessDocumentCreateResult.EMPTY_DOCUMENT
        if (hasDocumentNumber(type.name, document.documentNumber.trim())) {
            return BusinessDocumentCreateResult.DUPLICATE_NUMBER
        }
        var contactDisplayNameSnapshot: String? = null
        if (document.contactId != null) {
            if (!contactExists(document.contactId)) return BusinessDocumentCreateResult.CONTACT_NOT_FOUND
            contactDisplayNameSnapshot = findContactDisplayName(document.contactId)
                ?.takeIf { it.isNotBlank() }
                ?: return BusinessDocumentCreateResult.CONTACT_NOT_FOUND
            val requiredRole = when (type) {
                BusinessDocumentType.PURCHASE -> "SUPPLIER"
                BusinessDocumentType.SALE -> "CUSTOMER"
            }
            if (!contactHasRole(document.contactId, requiredRole)) {
                return BusinessDocumentCreateResult.CONTACT_ROLE_MISMATCH
            }
        }

        for (line in lines) {
            if (
                line.documentId != document.id ||
                line.itemNameSnapshot.isBlank() ||
                line.unitSnapshot.isBlank() ||
                line.quantityMicros <= 0L ||
                line.unitPriceBaseUnits < 0L
            ) return BusinessDocumentCreateResult.INVALID_LINE
            if (findCatalogItem(line.catalogItemId) == null) {
                return BusinessDocumentCreateResult.ITEM_NOT_FOUND
            }
        }

        insertDocument(
            document.copy(
                documentType = type.name,
                documentNumber = document.documentNumber.trim(),
                currencyCode = document.currencyCode.trim().uppercase(Locale.ROOT),
                contactDisplayNameSnapshot = contactDisplayNameSnapshot
            )
        )
        insertLines(lines)
        return BusinessDocumentCreateResult.SAVED
    }

    /**
     * Posts a purchase/sale document and its inventory effects in one Room
     * transaction. If any sale line would make stock negative, no movement
     * is inserted and the document remains a draft.
     */
    @Transaction
    suspend fun postDocument(
        documentId: Long,
        postedAtEpochMillis: Long
    ): BusinessDocumentPostResult {
        val document = findDocument(documentId) ?: return BusinessDocumentPostResult.NOT_FOUND
        if (document.status != BusinessDocumentStatus.DRAFT.name) {
            return BusinessDocumentPostResult.ALREADY_POSTED
        }
        if (postedAtEpochMillis <= 0L) return BusinessDocumentPostResult.INVALID_LINE

        val type = runCatching { BusinessDocumentType.valueOf(document.documentType) }.getOrNull()
            ?: return BusinessDocumentPostResult.INVALID_LINE
        val lines = findLines(documentId)
        if (lines.isEmpty()) return BusinessDocumentPostResult.EMPTY_DOCUMENT

        val requiredByItem = linkedMapOf<Long, Long>()
        val itemById = linkedMapOf<Long, CatalogItemEntity>()
        for (line in lines) {
            if (line.quantityMicros <= 0L || line.unitPriceBaseUnits < 0L) {
                return BusinessDocumentPostResult.INVALID_LINE
            }
            val item = itemById[line.catalogItemId] ?: findCatalogItem(line.catalogItemId)
                ?: return BusinessDocumentPostResult.ITEM_NOT_FOUND
            val itemType = runCatching { CatalogItemType.valueOf(item.type) }.getOrNull()
                ?: return BusinessDocumentPostResult.INVALID_LINE
            itemById[item.id] = item
            if (itemType == CatalogItemType.STOCK_TRACKED) {
                val previous = requiredByItem[item.id] ?: 0L
                val next = runCatching { Math.addExact(previous, line.quantityMicros) }.getOrNull()
                    ?: return BusinessDocumentPostResult.STOCK_OVERFLOW
                requiredByItem[item.id] = next
            }
        }

        for ((itemId, required) in requiredByItem) {
            val current = getStockMicrosForPosting(itemId)
            val next = runCatching {
                if (type == BusinessDocumentType.PURCHASE) Math.addExact(current, required)
                else Math.subtractExact(current, required)
            }.getOrNull() ?: return BusinessDocumentPostResult.STOCK_OVERFLOW
            if (next < 0L) return BusinessDocumentPostResult.INSUFFICIENT_STOCK
        }

        val movementType = when (type) {
            BusinessDocumentType.PURCHASE -> InventoryMovementType.PURCHASE_IN
            BusinessDocumentType.SALE -> InventoryMovementType.SALE_OUT
        }
        val movements = lines.mapNotNull { line ->
            val item = itemById.getValue(line.catalogItemId)
            if (item.type != CatalogItemType.STOCK_TRACKED.name) return@mapNotNull null
            val movementId = (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L)
            InventoryMovementEntity(
                id = movementId,
                catalogItemId = line.catalogItemId,
                movementType = movementType.name,
                quantityMicros = line.quantityMicros,
                occurredAtEpochMillis = postedAtEpochMillis,
                sourceDocumentType = "${type.name}_INVOICE",
                sourceDocumentId = document.id,
                note = document.documentNumber
            )
        }

        val updated = markPosted(documentId, postedAtEpochMillis)
        if (updated != 1) return BusinessDocumentPostResult.ALREADY_POSTED
        if (movements.isNotEmpty()) insertInventoryMovements(movements)
        return BusinessDocumentPostResult.POSTED
    }
}
