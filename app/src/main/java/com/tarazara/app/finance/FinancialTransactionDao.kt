package com.tarazara.app.finance

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.util.Locale
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

enum class FinancialTransactionSaveResult {
    SAVED, INVALID_TRANSACTION, CONTACT_NOT_FOUND, CONTACT_INACTIVE,
    CONTACT_ROLE_MISMATCH, DOCUMENT_NOT_FOUND, DOCUMENT_NOT_POSTED,
    DOCUMENT_TYPE_MISMATCH, DOCUMENT_CONTACT_MISMATCH, CURRENCY_MISMATCH,
    ORIGINAL_NOT_FOUND, ORIGINAL_ALREADY_REVERSED, ORIGINAL_IS_REVERSAL,
    DUPLICATE_ID, ALLOCATION_NOT_ALLOWED, ALLOCATION_INVALID, ALLOCATION_EXCEEDS_TRANSACTION,
    DOCUMENT_AMOUNT_NOT_WHOLE_UNIT, DOCUMENT_ALREADY_FULLY_ALLOCATED,
    TREASURY_ACCOUNT_NOT_FOUND, TREASURY_ACCOUNT_INACTIVE, TREASURY_CURRENCY_MISMATCH, TREASURY_INSUFFICIENT_FUNDS, TREASURY_ACCOUNT_TYPE_MISMATCH
}

class FinancialTransactionRejectedException(
    val result: FinancialTransactionSaveResult
) : IllegalStateException("Financial transaction rejected: $result")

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

    @Query("SELECT name FROM treasury_accounts WHERE id = :accountId LIMIT 1")
    suspend fun findTreasuryAccountName(accountId: Long): String?

    @Query("SELECT * FROM treasury_accounts WHERE id = :accountId LIMIT 1")
    suspend fun findTreasuryAccount(accountId: Long): CashAccountEntity?

    @Query(
        "SELECT opening_balance_base_units + " +
            "COALESCE((SELECT SUM(CASE " +
            "WHEN t.reversal_of_transaction_id IS NOT NULL THEN " +
            "CASE WHEN t.transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN -t.amount_base_units ELSE t.amount_base_units END " +
            "ELSE CASE WHEN t.transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN t.amount_base_units ELSE -t.amount_base_units END END) " +
            "FROM financial_transactions t WHERE t.cash_account_id = :accountId), 0) + " +
            "COALESCE((SELECT SUM(CASE WHEN x.to_account_id = :accountId THEN x.amount_base_units " +
            "WHEN x.from_account_id = :accountId THEN -x.amount_base_units ELSE 0 END) " +
            "FROM treasury_transfers x WHERE x.to_account_id = :accountId OR x.from_account_id = :accountId), 0) " +
            "FROM treasury_accounts WHERE id = :accountId"
    )
    suspend fun getTreasuryAccountBalance(accountId: Long): Long?

    @Query("SELECT * FROM business_documents WHERE id = :documentId LIMIT 1")
    suspend fun findDocument(documentId: Long): com.tarazara.app.documents.BusinessDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(transaction: FinancialTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllocation(allocation: FinancialTransactionAllocationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllocations(allocations: List<FinancialTransactionAllocationEntity>)

    @Query("SELECT * FROM financial_transaction_allocations WHERE transaction_id = :transactionId AND reversal_of_allocation_id IS NULL ORDER BY id")
    suspend fun findOriginalAllocations(transactionId: Long): List<FinancialTransactionAllocationEntity>

    @Query("SELECT COALESCE(SUM(amount_base_units), 0) FROM financial_transaction_allocations WHERE transaction_id = :transactionId")
    suspend fun getTransactionAllocatedAmount(transactionId: Long): Long

    @Query(
        "SELECT COALESCE((SELECT SUM(amount_base_units) FROM financial_transaction_allocations WHERE document_id = :documentId), 0) + " +
            "COALESCE((SELECT SUM(CASE WHEN reversal_of_transaction_id IS NOT NULL THEN -amount_base_units ELSE amount_base_units END) " +
            "FROM financial_transactions WHERE document_id = :documentId), 0)"
    )
    suspend fun getDocumentAllocatedAmount(documentId: Long): Long

    @Query(
        "SELECT d.id AS documentId, " +
            "COALESCE((SELECT SUM(a.amount_base_units) FROM financial_transaction_allocations a WHERE a.document_id = d.id), 0) + " +
            "COALESCE((SELECT SUM(CASE WHEN t.reversal_of_transaction_id IS NOT NULL THEN -t.amount_base_units ELSE t.amount_base_units END) " +
            "FROM financial_transactions t WHERE t.document_id = d.id), 0) AS allocatedAmountBaseUnits " +
            "FROM business_documents d"
    )
    fun observeDocumentAllocationBalances(): Flow<List<DocumentAllocationBalance>>

    @Query("SELECT * FROM business_document_lines WHERE document_id = :documentId ORDER BY id")
    suspend fun findDocumentLinesForAllocation(documentId: Long): List<com.tarazara.app.documents.BusinessDocumentLineEntity>

    @Query("SELECT * FROM financial_transaction_allocations WHERE id = :id LIMIT 1")
    suspend fun findAllocation(id: Long): FinancialTransactionAllocationEntity?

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

        if (transaction.cashAccountId != null) {
            val account = findTreasuryAccount(transaction.cashAccountId)
                ?: return FinancialTransactionSaveResult.TREASURY_ACCOUNT_NOT_FOUND
            if (!account.isActive) return FinancialTransactionSaveResult.TREASURY_ACCOUNT_INACTIVE
            val normalizedCurrency = transaction.currencyCode.trim().uppercase(Locale.ROOT)
            if (account.currencyCode != normalizedCurrency) {
                return FinancialTransactionSaveResult.TREASURY_CURRENCY_MISMATCH
            }
            val expectedAccountType = when (method) {
                FinancialPaymentMethod.CASH -> CashAccountType.CASH.name
                FinancialPaymentMethod.CARD, FinancialPaymentMethod.BANK_TRANSFER, FinancialPaymentMethod.CHEQUE ->
                    CashAccountType.BANK.name
                FinancialPaymentMethod.OTHER -> null
            }
            if (expectedAccountType != null && account.accountType != expectedAccountType) {
                return FinancialTransactionSaveResult.TREASURY_ACCOUNT_TYPE_MISMATCH
            }
            if ((type == FinancialTransactionType.SUPPLIER_PAYMENT || type == FinancialTransactionType.EXPENSE) &&
                !account.allowNegativeBalance
            ) {
                val balance = getTreasuryAccountBalance(account.id)
                    ?: return FinancialTransactionSaveResult.TREASURY_ACCOUNT_NOT_FOUND
                if (balance < transaction.amountBaseUnits) {
                    return FinancialTransactionSaveResult.TREASURY_INSUFFICIENT_FUNDS
                }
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
                documentNumberSnapshot = documentNumberSnapshot,
                cashAccountNameSnapshot = transaction.cashAccountId?.let { findTreasuryAccountName(it) }
            )
        )
        return FinancialTransactionSaveResult.SAVED
    }

    /**
     * Saves a receipt/payment and all its invoice allocations atomically.
     * Throwing on any invalid allocation makes Room roll back the whole operation.
     */
    @Transaction
    suspend fun recordTransactionWithAllocations(
        transaction: FinancialTransactionEntity,
        allocations: List<FinancialTransactionAllocationEntity>
    ): FinancialTransactionSaveResult {
        val transactionResult = recordTransaction(transaction)
        if (transactionResult != FinancialTransactionSaveResult.SAVED) {
            throw FinancialTransactionRejectedException(transactionResult)
        }
        for (allocation in allocations) {
            if (allocation.transactionId != transaction.id) {
                throw FinancialTransactionRejectedException(FinancialTransactionSaveResult.ALLOCATION_INVALID)
            }
            val allocationResult = allocateToDocument(allocation)
            if (allocationResult != FinancialTransactionSaveResult.SAVED) {
                throw FinancialTransactionRejectedException(allocationResult)
            }
        }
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
        // Reversing an inflow removes money from its original account. Do not
        // allow that compensation to make a protected (non-negative) account overdrawn.
        val originalType = runCatching {
            FinancialTransactionType.valueOf(original.transactionType)
        }.getOrNull() ?: return FinancialTransactionSaveResult.INVALID_TRANSACTION
        if (
            original.cashAccountId != null &&
            originalType in setOf(FinancialTransactionType.CUSTOMER_RECEIPT, FinancialTransactionType.OTHER_INCOME)
        ) {
            val account = findTreasuryAccount(original.cashAccountId)
                ?: return FinancialTransactionSaveResult.TREASURY_ACCOUNT_NOT_FOUND
            if (!account.allowNegativeBalance) {
                val currentBalance = getTreasuryAccountBalance(account.id)
                    ?: return FinancialTransactionSaveResult.TREASURY_ACCOUNT_NOT_FOUND
                if (currentBalance < original.amountBaseUnits) {
                    return FinancialTransactionSaveResult.TREASURY_INSUFFICIENT_FUNDS
                }
            }
        }
        val originalAllocations = findOriginalAllocations(originalId)
        val compensatingAllocations = originalAllocations.map { allocation ->
            var allocationId = UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE
            if (allocationId == 0L) allocationId = 1L
            FinancialTransactionAllocationEntity(
                id = allocationId, transactionId = reversalId, documentId = allocation.documentId,
                amountBaseUnits = -allocation.amountBaseUnits, currencyCode = allocation.currencyCode,
                createdAtEpochMillis = createdAtEpochMillis,
                documentNumberSnapshot = allocation.documentNumberSnapshot,
                reversalOfAllocationId = allocation.id
            )
        }
        insertTransaction(
            original.copy(
                id = reversalId,
                occurredAtEpochMillis = occurredAtEpochMillis,
                createdAtEpochMillis = createdAtEpochMillis,
                reversalOfTransactionId = original.id,
                note = note.trim().ifBlank { "Reversal of " + original.id }
            )
        )
        if (compensatingAllocations.isNotEmpty()) insertAllocations(compensatingAllocations)
        return FinancialTransactionSaveResult.SAVED
    }

    @Transaction
    suspend fun allocateToDocument(allocation: FinancialTransactionAllocationEntity): FinancialTransactionSaveResult {
        if (allocation.id <= 0L || allocation.amountBaseUnits <= 0L ||
            !allocation.currencyCode.matches(Regex("[A-Za-z]{3}")) ||
            allocation.createdAtEpochMillis <= 0L || allocation.reversalOfAllocationId != null
        ) return FinancialTransactionSaveResult.ALLOCATION_INVALID
        if (findAllocation(allocation.id) != null) return FinancialTransactionSaveResult.DUPLICATE_ID
        val transaction = findTransaction(allocation.transactionId)
            ?: return FinancialTransactionSaveResult.ALLOCATION_NOT_ALLOWED
        if (transaction.reversalOfTransactionId != null || hasReversal(transaction.id) || transaction.documentId != null) {
            // Legacy direct invoice links are counted as full allocations by the balance query.
            return FinancialTransactionSaveResult.ALLOCATION_NOT_ALLOWED
        }
        val type = runCatching { FinancialTransactionType.valueOf(transaction.transactionType) }.getOrNull()
            ?: return FinancialTransactionSaveResult.ALLOCATION_NOT_ALLOWED
        val expectedType = when (type) {
            FinancialTransactionType.CUSTOMER_RECEIPT -> "SALE"
            FinancialTransactionType.SUPPLIER_PAYMENT -> "PURCHASE"
            else -> return FinancialTransactionSaveResult.ALLOCATION_NOT_ALLOWED
        }
        val document = findDocument(allocation.documentId)
            ?: return FinancialTransactionSaveResult.DOCUMENT_NOT_FOUND
        if (document.status != "POSTED") return FinancialTransactionSaveResult.DOCUMENT_NOT_POSTED
        if (document.documentType != expectedType) return FinancialTransactionSaveResult.DOCUMENT_TYPE_MISMATCH
        if (transaction.contactId == null || document.contactId != transaction.contactId) {
            return FinancialTransactionSaveResult.DOCUMENT_CONTACT_MISMATCH
        }
        val currency = transaction.currencyCode.uppercase(Locale.ROOT)
        if (allocation.currencyCode.uppercase(Locale.ROOT) != currency || document.currencyCode != currency) {
            return FinancialTransactionSaveResult.CURRENCY_MISMATCH
        }
        val nextTransactionAllocated = runCatching {
            Math.addExact(getTransactionAllocatedAmount(transaction.id), allocation.amountBaseUnits)
        }.getOrNull() ?: return FinancialTransactionSaveResult.ALLOCATION_EXCEEDS_TRANSACTION
        if (nextTransactionAllocated > transaction.amountBaseUnits) {
            return FinancialTransactionSaveResult.ALLOCATION_EXCEEDS_TRANSACTION
        }
        val lines = findDocumentLinesForAllocation(document.id)
        if (lines.isEmpty()) return FinancialTransactionSaveResult.DOCUMENT_AMOUNT_NOT_WHOLE_UNIT
        val documentTotal = try {
            lines.fold(BigDecimal.ZERO) { sum, line ->
                sum.add(BigDecimal.valueOf(line.quantityMicros)
                    .multiply(BigDecimal.valueOf(line.unitPriceBaseUnits))
                    .divide(BigDecimal.valueOf(1_000_000L), 12, RoundingMode.UNNECESSARY))
            }.longValueExact()
        } catch (_: ArithmeticException) {
            return FinancialTransactionSaveResult.DOCUMENT_AMOUNT_NOT_WHOLE_UNIT
        }
        val nextDocumentAllocated = runCatching {
            Math.addExact(getDocumentAllocatedAmount(document.id), allocation.amountBaseUnits)
        }.getOrNull() ?: return FinancialTransactionSaveResult.DOCUMENT_ALREADY_FULLY_ALLOCATED
        if (nextDocumentAllocated > documentTotal) {
            return FinancialTransactionSaveResult.DOCUMENT_ALREADY_FULLY_ALLOCATED
        }
        insertAllocation(allocation.copy(currencyCode = currency, documentNumberSnapshot = document.documentNumber))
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
