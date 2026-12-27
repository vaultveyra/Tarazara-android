package com.tarazara.app.finance

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.util.Locale

enum class FinancialTransactionSaveResult {
    SAVED, INVALID_TRANSACTION, CONTACT_NOT_FOUND, CONTACT_INACTIVE,
    CONTACT_ROLE_MISMATCH, DOCUMENT_NOT_FOUND, DOCUMENT_NOT_POSTED,
    DOCUMENT_TYPE_MISMATCH, DOCUMENT_CONTACT_MISMATCH, CURRENCY_MISMATCH,
    ORIGINAL_NOT_FOUND, ORIGINAL_ALREADY_REVERSED, ORIGINAL_IS_REVERSAL,
    DUPLICATE_ID
}

@Dao
interface FinancialTransactionDao {
    @Query("SELECT * FROM financial_transactions ORDER BY occurred_at_epoch_millis DESC, id DESC LIMIT 100")
    fun observeRecentTransactions(): Flow<List<FinancialTransactionEntity>>

    @Query("SELECT * FROM financial_transactions WHERE contact_id = :contactId ORDER BY occurred_at_epoch_millis DESC, id DESC")
    fun observeTransactionsForContact(contactId: Long): Flow<List<FinancialTransactionEntity>>

    @Query("SELECT * FROM financial_transactions WHERE id = :id LIMIT 1")
    suspend fun findTransaction(id: Long): FinancialTransactionEntity?

    @Query("SELECT * FROM financial_transactions WHERE reversal_of_transaction_id IS NOT NULL")
    fun observeReversals(): Flow<List<FinancialTransactionEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM financial_transactions WHERE id = :id)")
    suspend fun transactionExists(id: Long): Boolean

    @Query("SELECT is_active FROM contacts WHERE id = :contactId LIMIT 1")
    suspend fun contactIsActive(contactId: Long): Boolean?

    @Query("SELECT display_name FROM contacts WHERE id = :contactId LIMIT 1")
    suspend fun findContactName(contactId: Long): String?

    @Query("SELECT EXISTS(SELECT 1 FROM contact_roles WHERE contact_id = :contactId AND role = :role)")
    suspend fun contactHasRole(contactId: Long, role: String): Boolean

    @Query("SELECT * FROM business_documents WHERE id = :documentId LIMIT 1")
    suspend fun findDocument(documentId: Long): com.tarazara.app.documents.BusinessDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(transaction: FinancialTransactionEntity)

    @Transaction
    suspend fun recordTransaction(transaction: FinancialTransactionEntity): FinancialTransactionSaveResult {
        val type = runCatching { FinancialTransactionType.valueOf(transaction.transactionType) }.getOrNull()
            ?: return FinancialTransactionSaveResult.INVALID_TRANSACTION
        val method = runCatching { FinancialPaymentMethod.valueOf(transaction.paymentMethod) }.getOrNull()
            ?: return FinancialTransactionSaveResult.INVALID_TRANSACTION
        if (
            transaction.id <= 0L || transaction.amountBaseUnits <= 0L ||
            !transaction.currencyCode.matches(Regex("[A-Za-z]{3}")) ||
            transaction.occurredAtEpochMillis <= 0L || transaction.createdAtEpochMillis <= 0L ||
            transaction.reversalOfTransactionId != null
        ) return FinancialTransactionSaveResult.INVALID_TRANSACTION
        if (transactionExists(transaction.id)) return FinancialTransactionSaveResult.DUPLICATE_ID

        val requiredRole = when (type) {
            FinancialTransactionType.CUSTOMER_RECEIPT -> "CUSTOMER"
            FinancialTransactionType.SUPPLIER_PAYMENT -> "SUPPLIER"
            else -> null
        }
        if (requiredRole != null && transaction.contactId == null) return FinancialTransactionSaveResult.INVALID_TRANSACTION

        var contactSnapshot: String? = null
        if (transaction.contactId != null) {
            val active = contactIsActive(transaction.contactId)
                ?: return FinancialTransactionSaveResult.CONTACT_NOT_FOUND
            if (!active) return FinancialTransactionSaveResult.CONTACT_INACTIVE
            contactSnapshot = findContactName(transaction.contactId)?.takeIf { it.isNotBlank() }
                ?: return FinancialTransactionSaveResult.CONTACT_NOT_FOUND
            if (requiredRole != null && !contactHasRole(transaction.contactId, requiredRole)) {
                return FinancialTransactionSaveResult.CONTACT_ROLE_MISMATCH
            }
        }

        var documentNumberSnapshot: String? = null
        if (transaction.documentId != null) {
            val document = findDocument(transaction.documentId) ?: return FinancialTransactionSaveResult.DOCUMENT_NOT_FOUND
            if (document.status != "POSTED") return FinancialTransactionSaveResult.DOCUMENT_NOT_POSTED
            val expectedDocumentType = when (type) {
                FinancialTransactionType.CUSTOMER_RECEIPT -> "SALE"
                FinancialTransactionType.SUPPLIER_PAYMENT -> "PURCHASE"
                else -> return FinancialTransactionSaveResult.DOCUMENT_TYPE_MISMATCH
            }
            if (document.documentType != expectedDocumentType) return FinancialTransactionSaveResult.DOCUMENT_TYPE_MISMATCH
            if (transaction.contactId == null || document.contactId != transaction.contactId) {
                return FinancialTransactionSaveResult.DOCUMENT_CONTACT_MISMATCH
            }
            if (document.currencyCode != transaction.currencyCode.trim().uppercase(Locale.ROOT)) {
                return FinancialTransactionSaveResult.CURRENCY_MISMATCH
            }
            documentNumberSnapshot = document.documentNumber
        }

        insertTransaction(
            transaction.copy(
                transactionType = type.name,
                paymentMethod = method.name,
                currencyCode = transaction.currencyCode.trim().uppercase(Locale.ROOT),
                contactDisplayNameSnapshot = contactSnapshot,
                documentNumberSnapshot = documentNumberSnapshot
            )
        )
        return FinancialTransactionSaveResult.SAVED
    }

    /** Appends a compensating row; the original row is never modified or deleted. */
    @Transaction
    suspend fun reverseTransaction(
        originalId: Long,
        reversalId: Long,
        occurredAtEpochMillis: Long,
        createdAtEpochMillis: Long,
        note: String
    ): FinancialTransactionSaveResult {
        val original = findTransaction(originalId) ?: return FinancialTransactionSaveResult.ORIGINAL_NOT_FOUND
        if (original.reversalOfTransactionId != null) return FinancialTransactionSaveResult.ORIGINAL_IS_REVERSAL
        if (hasReversal(originalId)) return FinancialTransactionSaveResult.ORIGINAL_ALREADY_REVERSED
        if (reversalId <= 0L || occurredAtEpochMillis <= 0L || createdAtEpochMillis <= 0L) {
            return FinancialTransactionSaveResult.INVALID_TRANSACTION
        }
        if (transactionExists(reversalId)) return FinancialTransactionSaveResult.DUPLICATE_ID
        insertTransaction(
            original.copy(
                id = reversalId,
                occurredAtEpochMillis = occurredAtEpochMillis,
                createdAtEpochMillis = createdAtEpochMillis,
                reversalOfTransactionId = original.id,
                note = note.trim().ifBlank { "Reversal of " + original.id }
            )
        )
        return FinancialTransactionSaveResult.SAVED
    }

    @Query("SELECT EXISTS(SELECT 1 FROM financial_transactions WHERE reversal_of_transaction_id = :originalId)")
    suspend fun hasReversal(originalId: Long): Boolean

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN reversal_of_transaction_id IS NOT NULL THEN " +
            "CASE WHEN transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN -amount_base_units ELSE amount_base_units END " +
            "ELSE CASE WHEN transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN amount_base_units ELSE -amount_base_units END END), 0) " +
            "FROM financial_transactions WHERE contact_id = :contactId AND currency_code = :currencyCode"
    )
    suspend fun getContactNetCashEffect(contactId: Long, currencyCode: String): Long
}
