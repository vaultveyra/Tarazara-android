package com.tarazara.app.finance

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tarazara.app.documents.BusinessDocumentEntity

/** Immutable invoice allocation; reversal rows carry the exact negative amount. */
@Entity(
    tableName = "financial_transaction_allocations",
    foreignKeys = [
        ForeignKey(entity = FinancialTransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = BusinessDocumentEntity::class, parentColumns = ["id"], childColumns = ["document_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = FinancialTransactionAllocationEntity::class, parentColumns = ["id"], childColumns = ["reversal_of_allocation_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["transaction_id", "document_id"]),
        Index(value = ["document_id", "created_at_epoch_millis"]),
        Index(value = ["reversal_of_allocation_id"], unique = true)
    ]
)
data class FinancialTransactionAllocationEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "transaction_id") val transactionId: Long,
    @ColumnInfo(name = "document_id") val documentId: Long,
    @ColumnInfo(name = "amount_base_units") val amountBaseUnits: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "document_number_snapshot") val documentNumberSnapshot: String? = null,
    @ColumnInfo(name = "reversal_of_allocation_id") val reversalOfAllocationId: Long? = null
)

/** Live net amount already allocated to each invoice, including compensating reversals. */
data class DocumentAllocationBalance(
    @androidx.room.ColumnInfo(name = "documentId") val documentId: Long,
    @androidx.room.ColumnInfo(name = "allocatedAmountBaseUnits") val allocatedAmountBaseUnits: Long
)
