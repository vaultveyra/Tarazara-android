package com.tarazara.app.finance

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CashAccountType { CASH, BANK }

@Entity(
    tableName = "treasury_accounts",
    indices = [Index(value = ["currency_code", "is_active"]), Index(value = ["account_type"])]
)
data class CashAccountEntity(
    @PrimaryKey val id: Long,
    val name: String,
    @ColumnInfo(name = "account_type") val accountType: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "opening_balance_base_units") val openingBalanceBaseUnits: Long = 0L,
    @ColumnInfo(name = "allow_negative_balance") val allowNegativeBalance: Boolean = false,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long
)

@Entity(
    tableName = "treasury_transfers",
    foreignKeys = [
        ForeignKey(entity = CashAccountEntity::class, parentColumns = ["id"], childColumns = ["from_account_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CashAccountEntity::class, parentColumns = ["id"], childColumns = ["to_account_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = TreasuryTransferEntity::class, parentColumns = ["id"], childColumns = ["reversal_of_transfer_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["from_account_id", "occurred_at_epoch_millis"]),
        Index(value = ["to_account_id", "occurred_at_epoch_millis"]),
        Index(value = ["reversal_of_transfer_id"], unique = true)
    ]
)
data class TreasuryTransferEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "from_account_id") val fromAccountId: Long,
    @ColumnInfo(name = "to_account_id") val toAccountId: Long,
    @ColumnInfo(name = "amount_base_units") val amountBaseUnits: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "occurred_at_epoch_millis") val occurredAtEpochMillis: Long,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    val note: String = "",
    @ColumnInfo(name = "reversal_of_transfer_id") val reversalOfTransferId: Long? = null,
    @ColumnInfo(name = "from_account_name_snapshot") val fromAccountNameSnapshot: String? = null,
    @ColumnInfo(name = "to_account_name_snapshot") val toAccountNameSnapshot: String? = null
)

data class TreasuryAccountBalance(
    @ColumnInfo(name = "accountId") val accountId: Long,
    val name: String,
    @ColumnInfo(name = "accountType") val accountType: String,
    @ColumnInfo(name = "currencyCode") val currencyCode: String,
    @ColumnInfo(name = "openingBalanceBaseUnits") val openingBalanceBaseUnits: Long,
    @ColumnInfo(name = "balanceBaseUnits") val balanceBaseUnits: Long,
    @ColumnInfo(name = "allowNegativeBalance") val allowNegativeBalance: Boolean,
    @ColumnInfo(name = "isActive") val isActive: Boolean
)
