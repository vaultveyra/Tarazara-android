package com.tarazara.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.tarazara.app.catalog.CatalogItemDao
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.catalog.CatalogOptionDao
import com.tarazara.app.catalog.CatalogCategoryEntity
import com.tarazara.app.catalog.CatalogUnitEntity
import com.tarazara.app.inventory.InventoryMovementDao
import com.tarazara.app.inventory.InventoryMovementEntity
import com.tarazara.app.documents.BusinessDocumentDao
import com.tarazara.app.documents.BusinessDocumentEntity
import com.tarazara.app.documents.BusinessDocumentLineEntity
import com.tarazara.app.contacts.ContactDao
import com.tarazara.app.contacts.ContactEntity
import com.tarazara.app.contacts.ContactRoleEntity
import com.tarazara.app.finance.FinancialTransactionDao
import com.tarazara.app.finance.FinancialTransactionEntity
import com.tarazara.app.finance.FinancialTransactionAllocationEntity
import com.tarazara.app.finance.CashAccountEntity
import com.tarazara.app.finance.TreasuryTransferEntity
import com.tarazara.app.finance.TreasuryDao

@Database(
    entities = [CatalogItemEntity::class, CatalogCategoryEntity::class, CatalogUnitEntity::class, InventoryMovementEntity::class, BusinessDocumentEntity::class, BusinessDocumentLineEntity::class, ContactEntity::class, ContactRoleEntity::class, FinancialTransactionEntity::class, FinancialTransactionAllocationEntity::class, CashAccountEntity::class, TreasuryTransferEntity::class],
    version = 9,
    exportSchema = true
)
abstract class TarazaraDatabase : RoomDatabase() {
    abstract fun catalogItemDao(): CatalogItemDao
    abstract fun catalogOptionDao(): CatalogOptionDao
    abstract fun inventoryMovementDao(): InventoryMovementDao
    abstract fun businessDocumentDao(): BusinessDocumentDao
    abstract fun contactDao(): ContactDao
    abstract fun financialTransactionDao(): FinancialTransactionDao
    abstract fun treasuryDao(): TreasuryDao

    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS catalog_categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_catalog_categories_name ON catalog_categories(name)")
                db.execSQL("CREATE TABLE IF NOT EXISTS catalog_units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_catalog_units_name ON catalog_units(name)")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS inventory_movements (" +
                        "id INTEGER NOT NULL PRIMARY KEY, catalog_item_id INTEGER NOT NULL, " +
                        "movement_type TEXT NOT NULL, quantity_micros INTEGER NOT NULL, " +
                        "occurred_at_epoch_millis INTEGER NOT NULL, source_document_type TEXT, " +
                        "source_document_id INTEGER, note TEXT NOT NULL, created_by TEXT, " +
                        "reversal_of_movement_id INTEGER, " +
                        "FOREIGN KEY(catalog_item_id) REFERENCES catalog_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(reversal_of_movement_id) REFERENCES inventory_movements(id) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_inventory_movements_catalog_item_id_occurred_at_epoch_millis ON inventory_movements(catalog_item_id, occurred_at_epoch_millis)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_inventory_movements_reversal_of_movement_id ON inventory_movements(reversal_of_movement_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_inventory_movements_source_document_type_source_document_id ON inventory_movements(source_document_type, source_document_id)")
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS business_documents (" +
                        "id INTEGER NOT NULL PRIMARY KEY, document_type TEXT NOT NULL, " +
                        "document_number TEXT NOT NULL, currency_code TEXT NOT NULL, " +
                        "status TEXT NOT NULL, created_at_epoch_millis INTEGER NOT NULL, " +
                        "posted_at_epoch_millis INTEGER, note TEXT NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_business_documents_document_type_document_number ON business_documents(document_type, document_number)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS business_document_lines (" +
                        "id INTEGER NOT NULL PRIMARY KEY, document_id INTEGER NOT NULL, " +
                        "catalog_item_id INTEGER NOT NULL, item_name_snapshot TEXT NOT NULL, " +
                        "unit_snapshot TEXT NOT NULL, quantity_micros INTEGER NOT NULL, " +
                        "unit_price_base_units INTEGER NOT NULL, " +
                        "FOREIGN KEY(document_id) REFERENCES business_documents(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(catalog_item_id) REFERENCES catalog_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_business_document_lines_document_id ON business_document_lines(document_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_business_document_lines_catalog_item_id ON business_document_lines(catalog_item_id)")
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS contacts (" +
                        "id INTEGER NOT NULL PRIMARY KEY, person_type TEXT NOT NULL, " +
                        "display_name TEXT NOT NULL, company_name TEXT, representative_name TEXT, " +
                        "national_id TEXT, economic_code TEXT, registration_number TEXT, " +
                        "phone TEXT, mobile TEXT, email TEXT, address TEXT, postal_code TEXT, " +
                        "notes TEXT NOT NULL, credit_limit_base_units INTEGER, is_active INTEGER NOT NULL, " +
                        "created_at_epoch_millis INTEGER NOT NULL, updated_at_epoch_millis INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contacts_display_name ON contacts(display_name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contacts_mobile ON contacts(mobile)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contacts_national_id ON contacts(national_id)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS contact_roles (" +
                        "contact_id INTEGER NOT NULL, role TEXT NOT NULL, " +
                        "PRIMARY KEY(contact_id, role), " +
                        "FOREIGN KEY(contact_id) REFERENCES contacts(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contact_roles_role ON contact_roles(role)")
                db.execSQL(
                    "ALTER TABLE business_documents ADD COLUMN contact_id INTEGER " +
                        "REFERENCES contacts(id) ON UPDATE NO ACTION ON DELETE RESTRICT"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_business_documents_contact_id ON business_documents(contact_id)")
            }
        }

        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE business_documents ADD COLUMN contact_display_name_snapshot TEXT")
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS financial_transactions (" +
                        "id INTEGER NOT NULL PRIMARY KEY, transaction_type TEXT NOT NULL, " +
                        "payment_method TEXT NOT NULL, amount_base_units INTEGER NOT NULL, " +
                        "currency_code TEXT NOT NULL, occurred_at_epoch_millis INTEGER NOT NULL, " +
                        "created_at_epoch_millis INTEGER NOT NULL, contact_id INTEGER, " +
                        "contact_display_name_snapshot TEXT, document_id INTEGER, " +
                        "document_number_snapshot TEXT, reversal_of_transaction_id INTEGER, note TEXT NOT NULL, " +
                        "FOREIGN KEY(contact_id) REFERENCES contacts(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(document_id) REFERENCES business_documents(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(reversal_of_transaction_id) REFERENCES financial_transactions(id) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_transactions_occurred_at_epoch_millis ON financial_transactions(occurred_at_epoch_millis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_transactions_contact_id_occurred_at_epoch_millis ON financial_transactions(contact_id, occurred_at_epoch_millis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_transactions_document_id ON financial_transactions(document_id)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_financial_transactions_reversal_of_transaction_id ON financial_transactions(reversal_of_transaction_id)")
            }
        }


        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS financial_transaction_allocations (" +
                        "id INTEGER NOT NULL PRIMARY KEY, transaction_id INTEGER NOT NULL, document_id INTEGER NOT NULL, " +
                        "amount_base_units INTEGER NOT NULL, currency_code TEXT NOT NULL, created_at_epoch_millis INTEGER NOT NULL, " +
                        "document_number_snapshot TEXT, reversal_of_allocation_id INTEGER, " +
                        "FOREIGN KEY(transaction_id) REFERENCES financial_transactions(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(document_id) REFERENCES business_documents(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(reversal_of_allocation_id) REFERENCES financial_transaction_allocations(id) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_transaction_allocations_transaction_id_document_id ON financial_transaction_allocations(transaction_id, document_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_transaction_allocations_document_id_created_at_epoch_millis ON financial_transaction_allocations(document_id, created_at_epoch_millis)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_financial_transaction_allocations_reversal_of_allocation_id ON financial_transaction_allocations(reversal_of_allocation_id)")
            }
        }


        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS treasury_accounts (" +
                        "id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL, account_type TEXT NOT NULL, " +
                        "currency_code TEXT NOT NULL, opening_balance_base_units INTEGER NOT NULL, " +
                        "allow_negative_balance INTEGER NOT NULL, is_active INTEGER NOT NULL, " +
                        "created_at_epoch_millis INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_treasury_accounts_currency_code_is_active ON treasury_accounts(currency_code, is_active)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_treasury_accounts_account_type ON treasury_accounts(account_type)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS treasury_transfers (" +
                        "id INTEGER NOT NULL PRIMARY KEY, from_account_id INTEGER NOT NULL, to_account_id INTEGER NOT NULL, " +
                        "amount_base_units INTEGER NOT NULL, currency_code TEXT NOT NULL, occurred_at_epoch_millis INTEGER NOT NULL, " +
                        "created_at_epoch_millis INTEGER NOT NULL, note TEXT NOT NULL, reversal_of_transfer_id INTEGER, " +
                        "from_account_name_snapshot TEXT, to_account_name_snapshot TEXT, " +
                        "FOREIGN KEY(from_account_id) REFERENCES treasury_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(to_account_id) REFERENCES treasury_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(reversal_of_transfer_id) REFERENCES treasury_transfers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_treasury_transfers_from_account_id_occurred_at_epoch_millis ON treasury_transfers(from_account_id, occurred_at_epoch_millis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_treasury_transfers_to_account_id_occurred_at_epoch_millis ON treasury_transfers(to_account_id, occurred_at_epoch_millis)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_treasury_transfers_reversal_of_transfer_id ON treasury_transfers(reversal_of_transfer_id)")
                db.execSQL(
                    "ALTER TABLE financial_transactions ADD COLUMN cash_account_id INTEGER " +
                        "REFERENCES treasury_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT"
                )
                db.execSQL("ALTER TABLE financial_transactions ADD COLUMN cash_account_name_snapshot TEXT"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_transactions_cash_account_id ON financial_transactions(cash_account_id)")
            }
        }

        @Volatile private var instance: TarazaraDatabase? = null

        fun getInstance(context: Context): TarazaraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, TarazaraDatabase::class.java, "tarazara.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                    .also { instance = it }
            }
    }
}
