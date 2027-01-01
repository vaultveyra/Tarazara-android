package com.tarazara.app.finance

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tarazara.app.contacts.ContactEntity
import com.tarazara.app.documents.BusinessDocumentEntity

enum class FinancialTransactionType { CUSTOMER_RECEIPT, SUPPLIER_PAYMENT, OTHER_INCOME, EXPENSE }
enum class FinancialPaymentMethod { CASH, CARD, BANK_TRANSFER, CHEQUE, OTHER }

@Entity(
    tableName = "financial_transactions",
    foreignKeys = [
        ForeignKey(entity = ContactEntity::class, parentColumns = ["id"], childColumns = ["contact_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = BusinessDocumentEntity::class, parentColumns = ["id"], childColumns = ["document_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CashAccountEntity::class, parentColumns = ["id"], childColumns = ["cash_account_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = FinancialTransactionEntity::class, parentColumns = ["id"], childColumns = ["reversal_of_transaction_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["occurred_at_epoch_millis"]),
        Index(value = ["contact_id", "occurred_at_epoch_millis"]),
        Index(value = ["document_id"]),
        Index(value = ["cash_account_id"]),
        Index(value = ["reversal_of_transaction_id"], unique = true)
    ]
)
data class FinancialTransactionEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "transaction_type") val transactionType: String,
    @ColumnInfo(name = "payment_method") val paymentMethod: String,
    @ColumnInfo(name = "amount_base_units") val amountBaseUnits: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "occurred_at_epoch_millis") val occurredAtEpochMillis: Long,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "contact_id") val contactId: Long? = null,
    @ColumnInfo(name = "contact_display_name_snapshot") val contactDisplayNameSnapshot: String? = null,
    @ColumnInfo(name = "document_id") val documentId: Long? = null,
    @ColumnInfo(name = "document_number_snapshot") val documentNumberSnapshot: String? = null,
    @ColumnInfo(name = "reversal_of_transaction_id") val reversalOfTransactionId: Long? = null,
    @ColumnInfo(name = "cash_account_id") val cashAccountId: Long? = null,
    @ColumnInfo(name = "cash_account_name_snapshot") val cashAccountNameSnapshot: String? = null,
    val note: String = ""
)
