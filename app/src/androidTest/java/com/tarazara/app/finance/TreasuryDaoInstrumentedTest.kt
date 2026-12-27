package com.tarazara.app.finance

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.data.TarazaraDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TreasuryDaoInstrumentedTest {
    @Test
    fun accountBalancesIncludeOpeningFinancialEntriesTransfersAndReversals() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val treasury = db.treasuryDao()
            assertEquals(TreasurySaveResult.SAVED, treasury.createAccount(
                CashAccountEntity(1L, "صندوق اصلی", CashAccountType.CASH.name, "TST", 1_000L, false, true, 100L)
            ))
            assertEquals(TreasurySaveResult.SAVED, treasury.createAccount(
                CashAccountEntity(2L, "بانک اصلی", CashAccountType.BANK.name, "TST", 0L, false, true, 100L)
            ))
            val finance = db.financialTransactionDao()
            assertEquals(FinancialTransactionSaveResult.SAVED, finance.recordTransaction(
                FinancialTransactionEntity(
                    id = 10L, transactionType = FinancialTransactionType.EXPENSE.name,
                    paymentMethod = FinancialPaymentMethod.CASH.name, amountBaseUnits = 300L,
                    currencyCode = "TST", occurredAtEpochMillis = 200L, createdAtEpochMillis = 200L,
                    cashAccountId = 1L, note = "هزینه"
                )
            ))
            assertEquals(700L, treasury.getAccountBalanceBaseUnits(1L))
            assertEquals(FinancialTransactionSaveResult.TREASURY_INSUFFICIENT_FUNDS, finance.recordTransaction(
                FinancialTransactionEntity(
                    id = 12L, transactionType = FinancialTransactionType.EXPENSE.name,
                    paymentMethod = FinancialPaymentMethod.CASH.name, amountBaseUnits = 701L,
                    currencyCode = "TST", occurredAtEpochMillis = 205L, createdAtEpochMillis = 205L,
                    cashAccountId = 1L, note = "هزینه بیش از موجودی"
                )
            ))
            assertEquals(700L, treasury.getAccountBalanceBaseUnits(1L))
            assertEquals(TreasurySaveResult.INSUFFICIENT_FUNDS, treasury.recordTransfer(
                TreasuryTransferEntity(20L, 1L, 2L, 701L, "TST", 210L, 210L)
            ))
            assertEquals(TreasurySaveResult.SAVED, treasury.recordTransfer(
                TreasuryTransferEntity(21L, 1L, 2L, 400L, "TST", 220L, 220L)
            ))
            assertEquals(300L, treasury.getAccountBalanceBaseUnits(1L))
            assertEquals(400L, treasury.getAccountBalanceBaseUnits(2L))
            assertEquals(TreasurySaveResult.SAVED, treasury.reverseTransfer(21L, 22L, 230L, 230L, "برگشت انتقال"))
            assertEquals(700L, treasury.getAccountBalanceBaseUnits(1L))
            assertEquals(0L, treasury.getAccountBalanceBaseUnits(2L))
            assertEquals(FinancialTransactionSaveResult.SAVED, finance.reverseTransaction(10L, 11L, 240L, 240L, "برگشت هزینه"))
            assertEquals(1_000L, treasury.getAccountBalanceBaseUnits(1L))
            val cards = treasury.observeAccountsWithBalances().first()
            assertEquals(2, cards.size)
            assertEquals(1_000L, cards.first { it.accountId == 1L }.balanceBaseUnits)
            val statement = treasury.observeAccountStatement(1L).first()
            assertEquals(3, statement.size)
            assertEquals(-300L, statement.first { it.entryType == "EXPENSE" && !it.isReversal }.signedAmountBaseUnits)
            assertEquals(400L, statement.first { it.entryType == "TRANSFER_OUT" && it.isReversal }.signedAmountBaseUnits)
            assertEquals(300L, statement.first { it.entryType == "EXPENSE" && it.isReversal }.signedAmountBaseUnits)
            assertEquals(0L, statement.sumOf { it.signedAmountBaseUnits })
        } finally {
            db.close()
        }
    }

    @Test
    fun reversingSpentTreasuryIncomeCannotOverdrawProtectedAccount() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val treasury = db.treasuryDao()
            assertEquals(TreasurySaveResult.SAVED, treasury.createAccount(
                CashAccountEntity(1L, "صندوق", CashAccountType.CASH.name, "TST", 0L, false, true, 100L)
            ))
            val finance = db.financialTransactionDao()
            assertEquals(FinancialTransactionSaveResult.SAVED, finance.recordTransaction(
                FinancialTransactionEntity(
                    id = 40L, transactionType = FinancialTransactionType.OTHER_INCOME.name,
                    paymentMethod = FinancialPaymentMethod.CASH.name, amountBaseUnits = 500L,
                    currencyCode = "TST", occurredAtEpochMillis = 200L, createdAtEpochMillis = 200L,
                    cashAccountId = 1L, note = "درآمد"
                )
            ))
            assertEquals(FinancialTransactionSaveResult.SAVED, finance.recordTransaction(
                FinancialTransactionEntity(
                    id = 41L, transactionType = FinancialTransactionType.EXPENSE.name,
                    paymentMethod = FinancialPaymentMethod.CASH.name, amountBaseUnits = 400L,
                    currencyCode = "TST", occurredAtEpochMillis = 210L, createdAtEpochMillis = 210L,
                    cashAccountId = 1L, note = "هزینه از درآمد"
                )
            ))
            assertEquals(100L, treasury.getAccountBalanceBaseUnits(1L))
            assertEquals(
                FinancialTransactionSaveResult.TREASURY_INSUFFICIENT_FUNDS,
                finance.reverseTransaction(40L, 42L, 220L, 220L, "برگشت درآمد خرج‌شده")
            )
            assertEquals(100L, treasury.getAccountBalanceBaseUnits(1L))
            assertEquals(false, finance.transactionExists(42L))
            assertEquals(false, finance.hasReversal(40L))
        } finally {
            db.close()
        }
    }

    @Test
    fun inactiveOrWrongCurrencyAccountsRejectNewFinancialEntries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val treasury = db.treasuryDao()
            assertEquals(TreasurySaveResult.SAVED, treasury.createAccount(
                CashAccountEntity(1L, "صندوق", CashAccountType.CASH.name, "TST", 0L, false, true, 100L)
            ))
            val finance = db.financialTransactionDao()
            val wrongAccountType = finance.recordTransaction(
                FinancialTransactionEntity(
                    id = 29L, transactionType = FinancialTransactionType.OTHER_INCOME.name,
                    paymentMethod = FinancialPaymentMethod.BANK_TRANSFER.name, amountBaseUnits = 100L,
                    currencyCode = "TST", occurredAtEpochMillis = 190L, createdAtEpochMillis = 190L,
                    cashAccountId = 1L
                )
            )
            assertEquals(FinancialTransactionSaveResult.TREASURY_ACCOUNT_TYPE_MISMATCH, wrongAccountType)
            val wrongCurrency = finance.recordTransaction(
                FinancialTransactionEntity(
                    id = 30L, transactionType = FinancialTransactionType.OTHER_INCOME.name,
                    paymentMethod = FinancialPaymentMethod.CASH.name, amountBaseUnits = 100L,
                    currencyCode = "USD", occurredAtEpochMillis = 200L, createdAtEpochMillis = 200L,
                    cashAccountId = 1L
                )
            )
            assertEquals(FinancialTransactionSaveResult.TREASURY_CURRENCY_MISMATCH, wrongCurrency)
            treasury.updateAccountProfile(1L, "صندوق", false)
            val inactive = finance.recordTransaction(
                FinancialTransactionEntity(
                    id = 31L, transactionType = FinancialTransactionType.OTHER_INCOME.name,
                    paymentMethod = FinancialPaymentMethod.CASH.name, amountBaseUnits = 100L,
                    currencyCode = "TST", occurredAtEpochMillis = 200L, createdAtEpochMillis = 200L,
                    cashAccountId = 1L
                )
            )
            assertEquals(FinancialTransactionSaveResult.TREASURY_ACCOUNT_INACTIVE, inactive)
        } finally {
            db.close()
        }
    }
}
