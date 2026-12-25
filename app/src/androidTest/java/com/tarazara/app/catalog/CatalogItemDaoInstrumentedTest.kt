package com.tarazara.app.catalog

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.data.TarazaraDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogItemDaoInstrumentedTest {
    private lateinit var database: TarazaraDatabase
    private lateinit var dao: CatalogItemDao

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            TarazaraDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = database.catalogItemDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun duplicateSkuIsRejectedWithoutReplacingExistingItem() = runBlocking {
        assertEquals(CatalogSaveResult.SAVED, dao.upsertIfCodesAvailable(item(1L, "SKU-01")))
        assertEquals(
            CatalogSaveResult.DUPLICATE_SKU,
            dao.upsertIfCodesAvailable(item(2L, "sku-01", name = "قلم دوم"))
        )

        val rows = dao.observeAll().let { flow ->
            kotlinx.coroutines.flow.first(flow)
        }
        assertEquals(1, rows.size)
        assertEquals("قلم اول", rows.single().name)
    }

    @Test
    fun currentItemCanKeepItsOwnSkuAndBarcodeDuringEdit() = runBlocking {
        assertEquals(
            CatalogSaveResult.SAVED,
            dao.upsertIfCodesAvailable(item(7L, "EDIT-07", barcode = "6260000000007"))
        )

        val edited = item(
            7L,
            "EDIT-07",
            barcode = "6260000000007",
            name = "نام ویرایش‌شده"
        )
        assertEquals(CatalogSaveResult.SAVED, dao.upsertIfCodesAvailable(edited))

        val rows = kotlinx.coroutines.flow.first(dao.observeAll())
        assertEquals(1, rows.size)
        assertEquals("نام ویرایش‌شده", rows.single().name)
    }

    @Test
    fun duplicateBarcodeIsRejectedAndBlankCodesRemainOptional() = runBlocking {
        assertEquals(
            CatalogSaveResult.SAVED,
            dao.upsertIfCodesAvailable(item(10L, "A-10", barcode = "6260000000010"))
        )
        assertEquals(
            CatalogSaveResult.DUPLICATE_BARCODE,
            dao.upsertIfCodesAvailable(item(11L, "A-11", barcode = "6260000000010"))
        )
        assertEquals(CatalogSaveResult.SAVED, dao.upsertIfCodesAvailable(item(12L, "")))
        assertEquals(CatalogSaveResult.SAVED, dao.upsertIfCodesAvailable(item(13L, "")))

        val rows = kotlinx.coroutines.flow.first(dao.observeAll())
        assertEquals(3, rows.size)
        assertTrue(rows.any { it.id == 12L })
        assertTrue(rows.any { it.id == 13L })
    }

    private fun item(
        id: Long,
        sku: String,
        barcode: String = "",
        name: String = "قلم اول"
    ) = CatalogItemEntity(
        id = id,
        name = name,
        type = CatalogItemType.STOCK_TRACKED.name,
        category = "عمومی",
        sku = normalizeCatalogSku(sku),
        barcode = normalizeCatalogBarcode(barcode),
        unit = "عدد",
        purchasePrice = 10L,
        salePrice = 20L,
        minimumStockAlert = 2L,
        isActive = true
    )
}
