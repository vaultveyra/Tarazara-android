package com.tarazara.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.catalog.CatalogCategoryEntity
import com.tarazara.app.catalog.CatalogItemDao
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.catalog.CatalogOptionDao
import com.tarazara.app.catalog.CatalogUnitEntity
import com.tarazara.app.inventory.InventoryMovementType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@Database(
    entities = [CatalogItemEntity::class, CatalogCategoryEntity::class, CatalogUnitEntity::class],
    version = 2,
    exportSchema = false
)
abstract class LegacyTarazaraDatabaseV2 : RoomDatabase() {
    abstract fun catalogItemDao(): CatalogItemDao
    abstract fun catalogOptionDao(): CatalogOptionDao
}

@RunWith(AndroidJUnit4::class)
class TarazaraDatabaseMigrationTest {
    @Test
    fun migrationFromVersion2PreservesCatalogAndCreatesInventoryLedger() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "tarazara-migration-v2-v3-test.db"
        context.deleteDatabase(name)

        val legacy = Room.databaseBuilder(context, LegacyTarazaraDatabaseV2::class.java, name)
            .allowMainThreadQueries()
            .build()
        val item = CatalogItemEntity(
            id = 801L,
            name = "کالای باقی‌مانده از نسخه ۲",
            type = "STOCK_TRACKED",
            category = "آزمایشی",
            sku = "MIG-801",
            barcode = "801",
            unit = "عدد",
            purchasePrice = 120L,
            salePrice = 180L,
            minimumStockAlert = 2L,
            isActive = true
        )
        legacy.catalogItemDao().upsert(item)
        legacy.catalogOptionDao().insertCategory("آزمایشی")
        legacy.catalogOptionDao().insertUnit("عدد")
        legacy.close()

        val migrated = Room.databaseBuilder(context, TarazaraDatabase::class.java, name)
            .addMigrations(TarazaraDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val preserved = migrated.catalogItemDao().observeAll()
            val stored = kotlinx.coroutines.flow.first(preserved).single()
            assertEquals(item.id, stored.id)
            assertEquals(item.name, stored.name)
            assertEquals(item.sku, stored.sku)
            assertEquals(listOf("آزمایشی"), kotlinx.coroutines.flow.first(migrated.catalogOptionDao().observeCategories()))
            assertEquals(listOf("عدد"), kotlinx.coroutines.flow.first(migrated.catalogOptionDao().observeUnits()))

            assertEquals(0L, migrated.inventoryMovementDao().getStockMicros(item.id))
            assertEquals(
                com.tarazara.app.inventory.InventoryMovementSaveResult.SAVED,
                migrated.inventoryMovementDao().recordMovement(
                    com.tarazara.app.inventory.InventoryMovementEntity(
                        id = 802L,
                        catalogItemId = item.id,
                        movementType = InventoryMovementType.OPENING_IN.name,
                        quantityMicros = 4_000_000L,
                        occurredAtEpochMillis = 100L,
                        note = "پس از مهاجرت"
                    )
                )
            )
            assertEquals(4_000_000L, migrated.inventoryMovementDao().getStockMicros(item.id))
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
