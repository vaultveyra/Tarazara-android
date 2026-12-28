package com.tarazara.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.inventory.InventoryMovementEntity
import com.tarazara.app.inventory.InventoryMovementSaveResult
import com.tarazara.app.inventory.InventoryMovementType
import com.tarazara.app.documents.BusinessDocumentCreateResult
import com.tarazara.app.documents.BusinessDocumentEntity
import com.tarazara.app.documents.BusinessDocumentLineEntity
import com.tarazara.app.documents.BusinessDocumentPostResult
import com.tarazara.app.documents.BusinessDocumentType
import com.tarazara.app.contacts.ContactEntity
import com.tarazara.app.contacts.ContactPersonType
import com.tarazara.app.contacts.ContactRole
import com.tarazara.app.contacts.ContactSaveResult
import com.tarazara.app.finance.FinancialPaymentMethod
import com.tarazara.app.finance.FinancialTransactionEntity
import com.tarazara.app.finance.FinancialTransactionSaveResult
import com.tarazara.app.finance.FinancialTransactionType
import com.tarazara.app.finance.CashAccountEntity
import com.tarazara.app.finance.CashAccountType
import com.tarazara.app.finance.TreasurySaveResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TarazaraDatabaseMigrationTest {
    @Test
    fun migrationFromVersion1PreservesCatalogAndCreatesAllVersion9Tables() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "tarazara-migration-v1-v9-test.db"
        context.deleteDatabase(name)

        // Version 1 contains the catalog table; migration 1 -> 2 adds category/unit options.
        val legacyFile = context.getDatabasePath(name)
        legacyFile.parentFile?.mkdirs()
        val legacy = SQLiteDatabase.openOrCreateDatabase(legacyFile, null)
        try {
            legacy.execSQL(
                """
                CREATE TABLE catalog_items (
                    id INTEGER NOT NULL PRIMARY KEY,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    category TEXT NOT NULL,
                    sku TEXT NOT NULL,
                    barcode TEXT NOT NULL,
                    unit TEXT NOT NULL,
                    purchase_price INTEGER,
                    sale_price INTEGER NOT NULL,
                    minimum_stock_alert INTEGER,
                    is_active INTEGER NOT NULL,
                    updated_at_epoch_millis INTEGER NOT NULL
                )
                """.trimIndent()
            )
            legacy.execSQL("CREATE INDEX index_catalog_items_sku ON catalog_items(sku)")
            legacy.execSQL("CREATE INDEX index_catalog_items_barcode ON catalog_items(barcode)")
            legacy.execSQL(
                """
                INSERT INTO catalog_items (
                    id, name, type, category, sku, barcode, unit,
                    purchase_price, sale_price, minimum_stock_alert,
                    is_active, updated_at_epoch_millis
                ) VALUES (
                    701, 'کالای باقی‌مانده از نسخه ۱', 'STOCK_TRACKED', 'قدیمی',
                    'MIG-701', '701', 'عدد', 90, 140, 1, 1, 9876
                )
                """.trimIndent()
            )
            legacy.version = 1
        } finally {
            legacy.close()
        }

        val migrated = Room.databaseBuilder(context, TarazaraDatabase::class.java, name)
            .addMigrations(
                TarazaraDatabase.MIGRATION_1_2,
                TarazaraDatabase.MIGRATION_2_3,
                TarazaraDatabase.MIGRATION_3_4,
                TarazaraDatabase.MIGRATION_4_5,
                TarazaraDatabase.MIGRATION_5_6,
                TarazaraDatabase.MIGRATION_6_7,
                TarazaraDatabase.MIGRATION_7_8,
                TarazaraDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()
        try {
            val stored = migrated.catalogItemDao().observeAll().first().single()
            assertEquals(701L, stored.id)
            assertEquals("کالای باقی‌مانده از نسخه ۱", stored.name)
            assertEquals("MIG-701", stored.sku)
            assertEquals(9876L, stored.updatedAtEpochMillis)
            assertEquals(emptyList<String>(), migrated.catalogOptionDao().observeCategories().first())
            assertEquals(emptyList<String>(), migrated.catalogOptionDao().observeUnits().first())
            assertEquals(9, migrated.openHelper.writableDatabase.version)
            assertEquals(0L, migrated.inventoryMovementDao().getStockMicros(701L))
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migrationFromVersion2PreservesCatalogAndCreatesInventoryLedger() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "tarazara-migration-v2-v9-test.db"
        context.deleteDatabase(name)

        // Build a real v2 SQLite file directly. This avoids requiring KSP to generate
        // a second, test-only RoomDatabase implementation in androidTest sources.
        val legacyFile = context.getDatabasePath(name)
        legacyFile.parentFile?.mkdirs()
        val legacy = SQLiteDatabase.openOrCreateDatabase(legacyFile, null)
        try {
            legacy.execSQL(
                """
                CREATE TABLE catalog_items (
                    id INTEGER NOT NULL PRIMARY KEY,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    category TEXT NOT NULL,
                    sku TEXT NOT NULL,
                    barcode TEXT NOT NULL,
                    unit TEXT NOT NULL,
                    purchase_price INTEGER,
                    sale_price INTEGER NOT NULL,
                    minimum_stock_alert INTEGER,
                    is_active INTEGER NOT NULL,
                    updated_at_epoch_millis INTEGER NOT NULL
                )
                """.trimIndent()
            )
            legacy.execSQL("CREATE INDEX index_catalog_items_sku ON catalog_items(sku)")
            legacy.execSQL("CREATE INDEX index_catalog_items_barcode ON catalog_items(barcode)")
            legacy.execSQL(
                "CREATE TABLE catalog_categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)"
            )
            legacy.execSQL("CREATE UNIQUE INDEX index_catalog_categories_name ON catalog_categories(name)")
            legacy.execSQL(
                "CREATE TABLE catalog_units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)"
            )
            legacy.execSQL("CREATE UNIQUE INDEX index_catalog_units_name ON catalog_units(name)")
            legacy.execSQL(
                """
                INSERT INTO catalog_items (
                    id, name, type, category, sku, barcode, unit,
                    purchase_price, sale_price, minimum_stock_alert,
                    is_active, updated_at_epoch_millis
                ) VALUES (
                    801, 'کالای باقی‌مانده از نسخه ۲', 'STOCK_TRACKED', 'آزمایشی',
                    'MIG-801', '801', 'عدد', 120, 180, 2, 1, 12345
                )
                """.trimIndent()
            )
            legacy.execSQL("INSERT INTO catalog_categories(name) VALUES ('آزمایشی')")
            legacy.execSQL("INSERT INTO catalog_units(name) VALUES ('عدد')")
            legacy.version = 2
        } finally {
            legacy.close()
        }

        val migrated = Room.databaseBuilder(context, TarazaraDatabase::class.java, name)
            .addMigrations(TarazaraDatabase.MIGRATION_2_3, TarazaraDatabase.MIGRATION_3_4, TarazaraDatabase.MIGRATION_4_5, TarazaraDatabase.MIGRATION_5_6, TarazaraDatabase.MIGRATION_6_7, TarazaraDatabase.MIGRATION_7_8, TarazaraDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val stored = migrated.catalogItemDao().observeAll().first().single()
            assertEquals(801L, stored.id)
            assertEquals("کالای باقی‌مانده از نسخه ۲", stored.name)
            assertEquals("MIG-801", stored.sku)
            assertEquals(12345L, stored.updatedAtEpochMillis)
            assertEquals(listOf("آزمایشی"), migrated.catalogOptionDao().observeCategories().first())
            assertEquals(listOf("عدد"), migrated.catalogOptionDao().observeUnits().first())

            assertEquals(0L, migrated.inventoryMovementDao().getStockMicros(801L))
            assertEquals(
                InventoryMovementSaveResult.SAVED,
                migrated.inventoryMovementDao().recordMovement(
                    InventoryMovementEntity(
                        id = 802L,
                        catalogItemId = 801L,
                        movementType = InventoryMovementType.OPENING_IN.name,
                        quantityMicros = 4_000_000L,
                        occurredAtEpochMillis = 100L,
                        note = "پس از مهاجرت"
                    )
                )
            )
            assertEquals(4_000_000L, migrated.inventoryMovementDao().getStockMicros(801L))

            assertEquals(
                ContactSaveResult.SAVED,
                migrated.contactDao().saveContact(
                    ContactEntity(
                        id = 805L,
                        personType = ContactPersonType.LEGAL.name,
                        displayName = "تأمین‌کننده مهاجرت",
                        createdAtEpochMillis = 150L,
                        updatedAtEpochMillis = 150L
                    ),
                    setOf(ContactRole.SUPPLIER)
                )
            )
            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                migrated.businessDocumentDao().createDraft(
                    BusinessDocumentEntity(
                        id = 803L,
                        documentType = BusinessDocumentType.PURCHASE.name,
                        documentNumber = "MIG-P-803",
                        currencyCode = "TST",
                        createdAtEpochMillis = 200L,
                        contactId = 805L
                    ),
                    listOf(
                        BusinessDocumentLineEntity(
                            id = 804L,
                            documentId = 803L,
                            catalogItemId = 801L,
                            itemNameSnapshot = "کالای باقی‌مانده از نسخه ۲",
                            unitSnapshot = "عدد",
                            quantityMicros = 1_000_000L,
                            unitPriceBaseUnits = 120L
                        )
                    )
                )
            )
            assertEquals("تأمین‌کننده مهاجرت", migrated.businessDocumentDao().findDocument(803L)?.contactDisplayNameSnapshot)

            assertEquals(
                TreasurySaveResult.SAVED,
                migrated.treasuryDao().createAccount(
                    CashAccountEntity(
                        id = 808L,
                        name = "حساب آزمایشی",
                        accountType = CashAccountType.BANK.name,
                        currencyCode = "TST",
                        openingBalanceBaseUnits = 500L,
                        createdAtEpochMillis = 180L
                    )
                )
            )

            assertEquals(BusinessDocumentPostResult.POSTED, migrated.businessDocumentDao().postDocument(803L, 250L))
            assertEquals(
                FinancialTransactionSaveResult.SAVED,
                migrated.financialTransactionDao().recordTransaction(
                    FinancialTransactionEntity(
                        id = 806L,
                        transactionType = FinancialTransactionType.SUPPLIER_PAYMENT.name,
                        paymentMethod = FinancialPaymentMethod.BANK_TRANSFER.name,
                        amountBaseUnits = 120L,
                        currencyCode = "TST",
                        occurredAtEpochMillis = 260L,
                        createdAtEpochMillis = 260L,
                        contactId = 805L,
                        documentId = 803L,
                        cashAccountId = 808L
                    )
                )
            )
            assertEquals("تأمین‌کننده مهاجرت", migrated.financialTransactionDao().findTransaction(806L)?.contactDisplayNameSnapshot)
            assertEquals("MIG-P-803", migrated.financialTransactionDao().findTransaction(806L)?.documentNumberSnapshot)
            assertEquals(120L, migrated.financialTransactionDao().getDocumentAllocatedAmount(803L))
            assertEquals(380L, migrated.treasuryDao().getAccountBalanceBaseUnits(808L))
            assertEquals(
                FinancialTransactionSaveResult.SAVED,
                migrated.financialTransactionDao().reverseTransaction(806L, 807L, 270L, 270L, "برگشت پرداخت")
            )
            assertEquals(0L, migrated.financialTransactionDao().getDocumentAllocatedAmount(803L))
            assertEquals(500L, migrated.treasuryDao().getAccountBalanceBaseUnits(808L))
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
