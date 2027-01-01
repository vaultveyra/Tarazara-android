package com.tarazara.app.finance

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.util.Locale

data class TreasuryStatementEntry(
    val entryId: Long,
    val occurredAtEpochMillis: Long,
    val entryType: String,
    val signedAmountBaseUnits: Long,
    val counterpartySnapshot: String?,
    val referenceSnapshot: String?,
    val note: String,
    val isReversal: Boolean
)

enum class TreasurySaveResult {
    SAVED, INVALID_ACCOUNT, DUPLICATE_ID, ACCOUNT_NOT_FOUND, ACCOUNT_INACTIVE,
    CURRENCY_MISMATCH, SAME_ACCOUNT, INSUFFICIENT_FUNDS, TRANSFER_NOT_FOUND,
    TRANSFER_ALREADY_REVERSED, TRANSFER_IS_REVERSAL
}

@Dao
interface TreasuryDao {
    @Query(
        "SELECT a.id AS accountId, a.name AS name, a.account_type AS accountType, " +
            "a.currency_code AS currencyCode, a.opening_balance_base_units AS openingBalanceBaseUnits, " +
            "a.opening_balance_base_units + " +
            "COALESCE((SELECT SUM(CASE " +
            "WHEN t.reversal_of_transaction_id IS NOT NULL THEN " +
            "CASE WHEN t.transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN -t.amount_base_units ELSE t.amount_base_units END " +
            "ELSE CASE WHEN t.transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN t.amount_base_units ELSE -t.amount_base_units END END) " +
            "FROM financial_transactions t WHERE t.cash_account_id = a.id), 0) + " +
            "COALESCE((SELECT SUM(CASE WHEN x.to_account_id = a.id THEN x.amount_base_units " +
            "WHEN x.from_account_id = a.id THEN -x.amount_base_units ELSE 0 END) " +
            "FROM treasury_transfers x WHERE x.to_account_id = a.id OR x.from_account_id = a.id), 0) " +
            "AS balanceBaseUnits, a.allow_negative_balance AS allowNegativeBalance, a.is_active AS isActive " +
            "FROM treasury_accounts a ORDER BY a.is_active DESC, a.name COLLATE NOCASE"
    )
    fun observeAccountsWithBalances(): Flow<List<TreasuryAccountBalance>>

    @Query("SELECT * FROM treasury_accounts WHERE is_active = 1 ORDER BY name COLLATE NOCASE")
    fun observeActiveAccounts(): Flow<List<CashAccountEntity>>

    @Query("SELECT * FROM treasury_accounts WHERE id = :id LIMIT 1")
    suspend fun findAccount(id: Long): CashAccountEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM treasury_accounts WHERE id = :id)")
    suspend fun accountExists(id: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: CashAccountEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransfer(transfer: TreasuryTransferEntity)

    @Query("SELECT * FROM treasury_transfers ORDER BY occurred_at_epoch_millis DESC, id DESC LIMIT 50")
    fun observeRecentTransfers(): Flow<List<TreasuryTransferEntity>>

    @Query("SELECT * FROM treasury_transfers WHERE reversal_of_transfer_id IS NOT NULL")
    fun observeTransferReversals(): Flow<List<TreasuryTransferEntity>>

    @Query("SELECT * FROM treasury_transfers WHERE id = :id LIMIT 1")
    suspend fun findTransfer(id: Long): TreasuryTransferEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM treasury_transfers WHERE reversal_of_transfer_id = :id)")
    suspend fun hasTransferReversal(id: Long): Boolean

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
    suspend fun getAccountBalanceBaseUnits(accountId: Long): Long?

    @Query("UPDATE treasury_accounts SET name = :name, is_active = :isActive WHERE id = :id")
    suspend fun updateAccountProfile(id: Long, name: String, isActive: Boolean): Int

    @Transaction
    suspend fun createAccount(account: CashAccountEntity): TreasurySaveResult {
        if (account.id <= 0L || account.name.isBlank() ||
            runCatching { CashAccountType.valueOf(account.accountType) }.isFailure ||
            !account.currencyCode.matches(Regex("[A-Za-z]{3}")) ||
            account.openingBalanceBaseUnits < 0L || account.createdAtEpochMillis <= 0L
        ) return TreasurySaveResult.INVALID_ACCOUNT
        if (accountExists(account.id)) return TreasurySaveResult.DUPLICATE_ID
        insertAccount(account.copy(
            name = account.name.trim(),
            accountType = CashAccountType.valueOf(account.accountType).name,
            currencyCode = account.currencyCode.trim().uppercase(Locale.ROOT)
        ))
        return TreasurySaveResult.SAVED
    }

    @Transaction
    suspend fun recordTransfer(transfer: TreasuryTransferEntity): TreasurySaveResult {
        if (transfer.id <= 0L || transfer.fromAccountId <= 0L || transfer.toAccountId <= 0L ||
            transfer.fromAccountId == transfer.toAccountId || transfer.amountBaseUnits <= 0L ||
            !transfer.currencyCode.matches(Regex("[A-Za-z]{3}")) ||
            transfer.occurredAtEpochMillis <= 0L || transfer.createdAtEpochMillis <= 0L ||
            transfer.reversalOfTransferId != null
        ) return if (transfer.fromAccountId == transfer.toAccountId) TreasurySaveResult.SAME_ACCOUNT else TreasurySaveResult.INVALID_ACCOUNT
        if (findTransfer(transfer.id) != null) return TreasurySaveResult.DUPLICATE_ID
        val from = findAccount(transfer.fromAccountId) ?: return TreasurySaveResult.ACCOUNT_NOT_FOUND
        val to = findAccount(transfer.toAccountId) ?: return TreasurySaveResult.ACCOUNT_NOT_FOUND
        if (!from.isActive || !to.isActive) return TreasurySaveResult.ACCOUNT_INACTIVE
        val currency = transfer.currencyCode.trim().uppercase(Locale.ROOT)
        if (from.currencyCode != currency || to.currencyCode != currency) return TreasurySaveResult.CURRENCY_MISMATCH
        if (!from.allowNegativeBalance) {
            val balance = getAccountBalanceBaseUnits(from.id) ?: return TreasurySaveResult.ACCOUNT_NOT_FOUND
            if (balance < transfer.amountBaseUnits) return TreasurySaveResult.INSUFFICIENT_FUNDS
        }
        insertTransfer(transfer.copy(currencyCode = currency, note = transfer.note.trim(), fromAccountNameSnapshot = from.name, toAccountNameSnapshot = to.name))
        return TreasurySaveResult.SAVED
    }

    @Transaction
    suspend fun reverseTransfer(
        originalId: Long,
        reversalId: Long,
        occurredAtEpochMillis: Long,
        createdAtEpochMillis: Long,
        note: String
    ): TreasurySaveResult {
        val original = findTransfer(originalId) ?: return TreasurySaveResult.TRANSFER_NOT_FOUND
        if (original.reversalOfTransferId != null) return TreasurySaveResult.TRANSFER_IS_REVERSAL
        if (hasTransferReversal(originalId)) return TreasurySaveResult.TRANSFER_ALREADY_REVERSED
        if (reversalId <= 0L || occurredAtEpochMillis <= 0L || createdAtEpochMillis <= 0L) {
            return TreasurySaveResult.INVALID_ACCOUNT
        }
        if (findTransfer(reversalId) != null) return TreasurySaveResult.DUPLICATE_ID
        val destination = findAccount(original.toAccountId) ?: return TreasurySaveResult.ACCOUNT_NOT_FOUND
        if (!destination.allowNegativeBalance) {
            val balance = getAccountBalanceBaseUnits(destination.id) ?: return TreasurySaveResult.ACCOUNT_NOT_FOUND
            if (balance < original.amountBaseUnits) return TreasurySaveResult.INSUFFICIENT_FUNDS
        }
        insertTransfer(
            original.copy(
                id = reversalId,
                fromAccountId = original.toAccountId,
                toAccountId = original.fromAccountId,
                occurredAtEpochMillis = occurredAtEpochMillis,
                createdAtEpochMillis = createdAtEpochMillis,
                note = note.trim(),
                reversalOfTransferId = original.id,
                fromAccountNameSnapshot = original.toAccountNameSnapshot,
                toAccountNameSnapshot = original.fromAccountNameSnapshot
            )
        )
        return TreasurySaveResult.SAVED
    }

    @Query(
        "SELECT t.id AS entryId, t.occurred_at_epoch_millis AS occurredAtEpochMillis, " +
            "t.transaction_type AS entryType, " +
            "CASE WHEN t.reversal_of_transaction_id IS NOT NULL THEN " +
            "CASE WHEN t.transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN -t.amount_base_units ELSE t.amount_base_units END " +
            "ELSE CASE WHEN t.transaction_type IN ('CUSTOMER_RECEIPT','OTHER_INCOME') THEN t.amount_base_units ELSE -t.amount_base_units END END AS signedAmountBaseUnits, " +
            "t.contact_display_name_snapshot AS counterpartySnapshot, " +
            "t.document_number_snapshot AS referenceSnapshot, t.note AS note, " +
            "CASE WHEN t.reversal_of_transaction_id IS NOT NULL THEN 1 ELSE 0 END AS isReversal " +
            "FROM financial_transactions t WHERE t.cash_account_id = :accountId " +
            "UNION ALL " +
            "SELECT x.id AS entryId, x.occurred_at_epoch_millis AS occurredAtEpochMillis, " +
            "CASE WHEN x.from_account_id = :accountId THEN 'TRANSFER_OUT' ELSE 'TRANSFER_IN' END AS entryType, " +
            "CASE WHEN x.from_account_id = :accountId THEN -x.amount_base_units ELSE x.amount_base_units END AS signedAmountBaseUnits, " +
            "CASE WHEN x.from_account_id = :accountId THEN x.to_account_name_snapshot ELSE x.from_account_name_snapshot END AS counterpartySnapshot, " +
            "NULL AS referenceSnapshot, x.note AS note, " +
            "CASE WHEN x.reversal_of_transfer_id IS NOT NULL THEN 1 ELSE 0 END AS isReversal " +
            "FROM treasury_transfers x WHERE x.from_account_id = :accountId OR x.to_account_id = :accountId " +
            "ORDER BY occurredAtEpochMillis DESC, entryId DESC"
    )
    fun observeAccountStatement(accountId: Long): Flow<List<TreasuryStatementEntry>>
}
