package com.tarazara.app.inventory

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tarazara.app.catalog.CatalogItemEntity

/** Append-only ledger row. One base unit equals 1,000,000 quantity micros. */
@Entity(
    tableName = "inventory_movements",
    foreignKeys = [
        ForeignKey(entity = CatalogItemEntity::class, parentColumns = ["id"], childColumns = ["catalog_item_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = InventoryMovementEntity::class, parentColumns = ["id"], childColumns = ["reversal_of_movement_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["catalog_item_id", "occurred_at_epoch_millis"]),
        Index(value = ["reversal_of_movement_id"], unique = true),
        Index(value = ["source_document_type", "source_document_id"])
    ]
)
data class InventoryMovementEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "catalog_item_id") val catalogItemId: Long,
    @ColumnInfo(name = "movement_type") val movementType: String,
    @ColumnInfo(name = "quantity_micros") val quantityMicros: Long,
    @ColumnInfo(name = "occurred_at_epoch_millis") val occurredAtEpochMillis: Long,
    @ColumnInfo(name = "source_document_type") val sourceDocumentType: String? = null,
    @ColumnInfo(name = "source_document_id") val sourceDocumentId: Long? = null,
    val note: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "reversal_of_movement_id") val reversalOfMovementId: Long? = null
)

enum class InventoryMovementType(val isInbound: Boolean) {
    OPENING_IN(true), PURCHASE_IN(true), SALE_OUT(false), CUSTOMER_RETURN_IN(true),
    SUPPLIER_RETURN_OUT(false), ADJUSTMENT_IN(true), ADJUSTMENT_OUT(false)
}

fun InventoryMovementType.signedQuantity(quantityMicros: Long): Long {
    require(quantityMicros > 0L) { "Quantity must be positive" }
    return if (isInbound) quantityMicros else Math.negateExact(quantityMicros)
}

/** A reversal keeps the original type but contributes the opposite signed quantity. */
fun InventoryMovementType.effectiveSignedQuantity(
    quantityMicros: Long,
    isReversal: Boolean
): Long {
    val signed = signedQuantity(quantityMicros)
    return if (isReversal) Math.negateExact(signed) else signed
}
