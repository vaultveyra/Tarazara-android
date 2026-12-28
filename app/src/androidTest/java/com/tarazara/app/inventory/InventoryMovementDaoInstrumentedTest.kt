package com.tarazara.app.inventory

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.data.TarazaraDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InventoryMovementDaoInstrumentedTest {
    private lateinit var database: TarazaraDatabase
    private lateinit var dao: InventoryMovementDao

    @Before fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java).allowMainThreadQueries().build()
        dao = database.inventoryMovementDao()
    }

    @After fun closeDatabase() { database.close() }

    @Test fun stockIsDerivedAndReversalIsAppendOnly() = runBlocking {
        database.catalogItemDao().upsert(item(1L))
        assertEquals(InventoryMovementSaveResult.SAVED, dao.recordMovement(movement(10L, 1L, InventoryMovementType.OPENING_IN, 10_000_000L)))
        assertEquals(InventoryMovementSaveResult.SAVED, dao.recordMovement(movement(11L, 1L, InventoryMovementType.SALE_OUT, 3_000_000L)))
        assertEquals(7_000_000L, dao.getStockMicros(1L))
        assertEquals(
            InventoryMovementReverseResult.INVALID_REVERSAL_REQUEST,
            dao.reverseMovement(11L, 0L, 300L, "شناسه نامعتبر")
        )
        assertEquals(
            InventoryMovementReverseResult.INVALID_REVERSAL_REQUEST,
            dao.reverseMovement(11L, 13L, 0L, "زمان نامعتبر")
        )
        assertEquals(
            InventoryMovementReverseResult.DUPLICATE_ID,
            dao.reverseMovement(11L, 10L, 300L, "شناسه تکراری")
        )
        assertEquals(InventoryMovementReverseResult.SAVED, dao.reverseMovement(11L, 12L, 300L, "ابطال فروش", "tester"))
        assertEquals(10_000_000L, dao.getStockMicros(1L))
        assertEquals(listOf(11L), dao.observeReversedMovementIds(1L).first())
        assertEquals(InventoryMovementReverseResult.ALREADY_REVERSED, dao.reverseMovement(11L, 13L, 400L, "تلاش تکراری"))
        val rows = dao.observeMovements(1L).first()
        assertEquals(3, rows.size)
        val reversal = rows.first { it.id == 12L }
        assertEquals(11L, reversal.reversalOfMovementId)
        assertEquals(InventoryMovementType.SALE_OUT.name, reversal.movementType)
    }


    @Test fun onlyOneUnreversedOpeningMovementIsAllowedPerItem() = runBlocking {
        database.catalogItemDao().upsert(item(4L))
        assertEquals(
            InventoryMovementSaveResult.SAVED,
            dao.recordMovement(movement(40L, 4L, InventoryMovementType.OPENING_IN, 5_000_000L))
        )
        assertEquals(
            InventoryMovementSaveResult.DUPLICATE_OPENING,
            dao.recordMovement(movement(41L, 4L, InventoryMovementType.OPENING_IN, 9_000_000L))
        )
        assertEquals(
            InventoryMovementSaveResult.SAVED,
            dao.recordMovement(movement(42L, 4L, InventoryMovementType.PURCHASE_IN, 2_000_000L))
        )
        assertEquals(
            InventoryMovementReverseResult.SAVED,
            dao.reverseMovement(40L, 43L, 500L, "ابطال افتتاحیه")
        )
        assertEquals(2_000_000L, dao.getStockMicros(4L))
        assertEquals(
            InventoryMovementSaveResult.SAVED,
            dao.recordMovement(movement(44L, 4L, InventoryMovementType.OPENING_IN, 10_000_000L))
        )
        assertEquals(12_000_000L, dao.getStockMicros(4L))
    }

    @Test fun outboundCannotCreateNegativeStock() = runBlocking {
        database.catalogItemDao().upsert(item(2L))
        assertEquals(InventoryMovementSaveResult.NEGATIVE_STOCK, dao.recordMovement(movement(20L, 2L, InventoryMovementType.SALE_OUT, 1_000_000L)))
        assertEquals(0L, dao.getStockMicros(2L))
    }

    @Test fun serviceCannotReceiveStock() = runBlocking {
        database.catalogItemDao().upsert(item(3L, "SERVICE"))
        assertEquals(InventoryMovementSaveResult.ITEM_NOT_STOCK_TRACKED, dao.recordMovement(movement(30L, 3L, InventoryMovementType.PURCHASE_IN, 1_000_000L)))
        assertEquals(0L, dao.getStockMicros(3L))
    }

    private fun item(id: Long, type: String = "STOCK_TRACKED") = CatalogItemEntity(
        id = id, name = "کالای آزمایشی", type = type, category = "عمومی", sku = "INV-$id",
        barcode = "", unit = "عدد", purchasePrice = 100L, salePrice = 150L,
        minimumStockAlert = 1L, isActive = true
    )

    private fun movement(id: Long, itemId: Long, type: InventoryMovementType, quantityMicros: Long) =
        InventoryMovementEntity(id, itemId, type.name, quantityMicros, id * 10L, note = "آزمون")
}
