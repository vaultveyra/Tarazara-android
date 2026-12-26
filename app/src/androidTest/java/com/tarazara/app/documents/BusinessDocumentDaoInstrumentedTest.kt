package com.tarazara.app.documents

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.catalog.CatalogItemDao
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.data.TarazaraDatabase
import com.tarazara.app.inventory.InventoryMovementEntity
import com.tarazara.app.inventory.InventoryMovementSaveResult
import com.tarazara.app.inventory.InventoryMovementType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BusinessDocumentDaoInstrumentedTest {
    private fun catalogItem(id: Long, type: String = "STOCK_TRACKED") = CatalogItemEntity(
        id = id,
        name = "کالای آزمایشی",
        type = type,
        category = "آزمایش",
        sku = "DOC-$id",
        barcode = "",
        unit = "عدد",
        purchasePrice = 80L,
        salePrice = 120L,
        minimumStockAlert = null,
        isActive = true
    )

    private fun document(
        id: Long,
        type: BusinessDocumentType,
        number: String
    ) = BusinessDocumentEntity(
        id = id,
        documentType = type.name,
        documentNumber = number,
        currencyCode = "TST",
        createdAtEpochMillis = 100L
    )

    private fun line(
        id: Long,
        documentId: Long,
        itemId: Long,
        quantityMicros: Long,
        price: Long = 120L
    ) = BusinessDocumentLineEntity(
        id = id,
        documentId = documentId,
        catalogItemId = itemId,
        itemNameSnapshot = "نام زمان ثبت سند",
        unitSnapshot = "عدد",
        quantityMicros = quantityMicros,
        unitPriceMinorUnits = price
    )

    @Test
    fun purchaseAndSalePostInventoryAtomicallyAndCannotPostTwice() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.catalogItemDao().upsert(catalogItem(1L))
            val dao = db.businessDocumentDao()

            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                dao.createDraft(document(10L, BusinessDocumentType.PURCHASE, "P-10"), listOf(line(101L, 10L, 1L, 5_000_000L)))
            )
            assertEquals(BusinessDocumentPostResult.POSTED, dao.postDocument(10L, 200L))
            assertEquals(5_000_000L, db.inventoryMovementDao().getStockMicros(1L))

            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                dao.createDraft(document(11L, BusinessDocumentType.SALE, "S-11"), listOf(line(111L, 11L, 1L, 2_000_000L)))
            )
            assertEquals(BusinessDocumentPostResult.POSTED, dao.postDocument(11L, 300L))
            assertEquals(3_000_000L, db.inventoryMovementDao().getStockMicros(1L))
            assertEquals(BusinessDocumentPostResult.ALREADY_POSTED, dao.postDocument(11L, 400L))

            val movements = db.inventoryMovementDao().observeMovements(1L).first()
            assertEquals(2, movements.size)
            assertTrue(movements.any { it.sourceDocumentType == "PURCHASE_INVOICE" && it.sourceDocumentId == 10L })
            assertTrue(movements.any { it.sourceDocumentType == "SALE_INVOICE" && it.sourceDocumentId == 11L })
            assertEquals(BusinessDocumentStatus.POSTED.name, dao.findDocument(11L)?.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun insufficientSaleLeavesDraftAndDoesNotInsertPartialMovements() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.catalogItemDao().upsert(catalogItem(2L))
            assertEquals(
                InventoryMovementSaveResult.SAVED,
                db.inventoryMovementDao().recordMovement(
                    InventoryMovementEntity(
                        id = 21L,
                        catalogItemId = 2L,
                        movementType = InventoryMovementType.OPENING_IN.name,
                        quantityMicros = 2_000_000L,
                        occurredAtEpochMillis = 110L
                    )
                )
            )
            val dao = db.businessDocumentDao()
            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                dao.createDraft(document(20L, BusinessDocumentType.SALE, "S-20"), listOf(line(201L, 20L, 2L, 3_000_000L)))
            )

            assertEquals(BusinessDocumentPostResult.INSUFFICIENT_STOCK, dao.postDocument(20L, 220L))
            assertEquals(BusinessDocumentStatus.DRAFT.name, dao.findDocument(20L)?.status)
            assertEquals(2_000_000L, db.inventoryMovementDao().getStockMicros(2L))
            val movements = db.inventoryMovementDao().observeMovements(2L).first()
            assertEquals(1, movements.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun nonStockItemsCanBeDocumentedWithoutInventoryMovementAndKeepPriceSnapshot() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.catalogItemDao().upsert(catalogItem(3L, "NON_STOCK"))
            val dao = db.businessDocumentDao()
            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                dao.createDraft(document(30L, BusinessDocumentType.SALE, "S-30"), listOf(line(301L, 30L, 3L, 1_000_000L, 450L)))
            )

            val changed = catalogItem(3L, "NON_STOCK").copy(name = "نام جدید", salePrice = 999L)
            db.catalogItemDao().upsert(changed)

            assertEquals(BusinessDocumentPostResult.POSTED, dao.postDocument(30L, 330L))
            assertTrue(db.inventoryMovementDao().observeMovements(3L).first().isEmpty())
            val storedLine = dao.findLines(30L).single()
            assertEquals("نام زمان ثبت سند", storedLine.itemNameSnapshot)
            assertEquals(450L, storedLine.unitPriceMinorUnits)
            assertNotNull(dao.findDocument(30L))
        } finally {
            db.close()
        }
    }
}
