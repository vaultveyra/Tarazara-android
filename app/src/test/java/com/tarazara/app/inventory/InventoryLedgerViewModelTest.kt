package com.tarazara.app.inventory

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.tarazara.app.catalog.CatalogItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryLedgerViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeInventoryRepository
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: InventoryLedgerViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeInventoryRepository()
        store = ViewModelStore()
        viewModel = ViewModelProvider(
            store,
            InventoryLedgerViewModelFactory(repository)
        )[InventoryLedgerViewModel::class.java]
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun loadsStockTrackedItemsAndSelectsFirstItem() = runTest(dispatcher) {
        val item = stockItem(1L, "کالای آزمایشی")
        repository.items.value = listOf(item)
        repository.stockFor(1L).value = 2_500_000L

        advanceUntilIdle()

        assertEquals(listOf(item), viewModel.uiState.value.items)
        assertEquals(1L, viewModel.uiState.value.selectedItemId)
        assertEquals(2_500_000L, viewModel.uiState.value.stockMicros)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.loadFailed)
    }

    @Test
    fun selectingItemObservesItsStockMovementsAndReversals() = runTest(dispatcher) {
        val first = stockItem(1L, "کالای اول")
        val second = stockItem(2L, "کالای دوم")
        repository.items.value = listOf(first, second)
        repository.stockFor(2L).value = 7_000_000L
        val movement = movement(20L, 2L)
        repository.movementsFor(2L).value = listOf(movement)
        repository.reversedFor(2L).value = listOf(19L)

        advanceUntilIdle()
        viewModel.selectItem(2L)
        advanceUntilIdle()

        assertEquals(2L, viewModel.uiState.value.selectedItemId)
        assertEquals(7_000_000L, viewModel.uiState.value.stockMicros)
        assertEquals(listOf(movement), viewModel.uiState.value.movements)
        assertEquals(setOf(19L), viewModel.uiState.value.reversedMovementIds)
    }

    @Test
    fun recordMovementForwardsLedgerEntryAndExposesResult() = runTest(dispatcher) {
        repository.items.value = listOf(stockItem(3L, "کالای سوم"))
        repository.saveResult = InventoryMovementSaveResult.SAVED
        advanceUntilIdle()

        viewModel.recordMovement(InventoryMovementType.PURCHASE_IN, 1_250_000L, "  خرید آزمایشی  ")
        advanceUntilIdle()

        val saved = repository.savedMovement
        assertEquals(3L, saved?.catalogItemId)
        assertEquals(InventoryMovementType.PURCHASE_IN.name, saved?.movementType)
        assertEquals(1_250_000L, saved?.quantityMicros)
        assertEquals("خرید آزمایشی", saved?.note)
        assertTrue((saved?.id ?: 0L) > 0L)
        assertTrue((saved?.occurredAtEpochMillis ?: 0L) > 0L)
        assertEquals(InventoryMovementSaveResult.SAVED, viewModel.uiState.value.saveResult)
        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun recordMovementExceptionSetsFailureAndResetsSavingFlag() = runTest(dispatcher) {
        repository.items.value = listOf(stockItem(4L, "کالای چهارم"))
        repository.throwOnSave = true
        advanceUntilIdle()

        viewModel.recordMovement(InventoryMovementType.ADJUSTMENT_IN, 1L, "")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.actionFailed)
        assertFalse(viewModel.uiState.value.isSaving)
    }


    @Test
    fun recordMovementExposesDomainFailureResultAndResetsSavingFlag() = runTest(dispatcher) {
        repository.items.value = listOf(stockItem(7L, "کالای هفتم"))
        repository.saveResult = InventoryMovementSaveResult.NEGATIVE_STOCK
        advanceUntilIdle()

        viewModel.recordMovement(InventoryMovementType.ADJUSTMENT_OUT, 1_000_000L, "")
        advanceUntilIdle()

        assertEquals(InventoryMovementSaveResult.NEGATIVE_STOCK, viewModel.uiState.value.saveResult)
        assertFalse(viewModel.uiState.value.isSaving)
        assertFalse(viewModel.uiState.value.actionFailed)
    }

    @Test
    fun reverseMovementExceptionSetsFailureAndResetsReversingFlag() = runTest(dispatcher) {
        repository.throwOnReverse = true

        viewModel.reverseMovement(77L, "برگشت آزمایشی")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.actionFailed)
        assertFalse(viewModel.uiState.value.isReversing)
    }

    @Test
    fun cancellingSaveWhenViewModelIsClearedResetsSavingFlag() = runTest(dispatcher) {
        repository.items.value = listOf(stockItem(8L, "کالای هشتم"))
        repository.awaitCancellationOnSave = true
        advanceUntilIdle()

        viewModel.recordMovement(InventoryMovementType.PURCHASE_IN, 1_000_000L, "")
        runCurrent()
        assertTrue(viewModel.uiState.value.isSaving)

        store.clear()
        runCurrent()

        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun cancellingReversalWhenViewModelIsClearedResetsReversingFlag() = runTest(dispatcher) {
        repository.awaitCancellationOnReverse = true

        viewModel.reverseMovement(88L, "برگشت آزمایشی")
        runCurrent()
        assertTrue(viewModel.uiState.value.isReversing)

        store.clear()
        runCurrent()

        assertFalse(viewModel.uiState.value.isReversing)
    }

    @Test
    fun reverseMovementForwardsOriginalIdAndExposesResult() = runTest(dispatcher) {
        repository.reverseResult = InventoryMovementReverseResult.SAVED

        viewModel.reverseMovement(55L, "اصلاح آزمایشی")
        advanceUntilIdle()

        assertEquals(55L, repository.reversedMovementId)
        assertEquals("اصلاح آزمایشی", repository.reversalNote)
        assertTrue(repository.reversalId > 0L)
        assertTrue(repository.reversalTimestamp > 0L)
        assertEquals(InventoryMovementReverseResult.SAVED, viewModel.uiState.value.reverseResult)
        assertFalse(viewModel.uiState.value.isReversing)
    }

    @Test
    fun observationFailureCanBeRetried() = runTest(dispatcher) {
        repository.throwOnObserveItems = true
        viewModel.retryLoad()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.loadFailed)
        assertFalse(viewModel.uiState.value.isLoading)

        repository.throwOnObserveItems = false
        repository.items.value = listOf(stockItem(6L, "کالای بازیابی"))
        viewModel.retryLoad()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(6L, viewModel.uiState.value.selectedItemId)
    }

    private fun stockItem(id: Long, name: String) = CatalogItemEntity(
        id = id,
        name = name,
        type = "STOCK_TRACKED",
        category = "آزمایشی",
        sku = "SKU-$id",
        barcode = "",
        unit = "عدد",
        purchasePrice = null,
        salePrice = 100L,
        minimumStockAlert = null,
        isActive = true,
        updatedAtEpochMillis = 100L
    )

    private fun movement(id: Long, itemId: Long) = InventoryMovementEntity(
        id = id,
        catalogItemId = itemId,
        movementType = InventoryMovementType.PURCHASE_IN.name,
        quantityMicros = 1_000_000L,
        occurredAtEpochMillis = 100L,
        note = "ورود آزمایشی"
    )

    private class FakeInventoryRepository : InventoryRepositoryContract {
        val items = MutableStateFlow(emptyList<CatalogItemEntity>())
        private val stocks = mutableMapOf<Long, MutableStateFlow<Long>>()
        private val movementRows = mutableMapOf<Long, MutableStateFlow<List<InventoryMovementEntity>>>()
        private val reversedRows = mutableMapOf<Long, MutableStateFlow<List<Long>>>()
        var throwOnObserveItems = false
        var throwOnSave = false
        var throwOnReverse = false
        var awaitCancellationOnSave = false
        var awaitCancellationOnReverse = false
        var saveResult = InventoryMovementSaveResult.SAVED
        var reverseResult = InventoryMovementReverseResult.SAVED
        var savedMovement: InventoryMovementEntity? = null
        var reversedMovementId: Long? = null
        var reversalId = 0L
        var reversalTimestamp = 0L
        var reversalNote: String? = null

        fun stockFor(id: Long) = stocks.getOrPut(id) { MutableStateFlow(0L) }
        fun movementsFor(id: Long) = movementRows.getOrPut(id) { MutableStateFlow(emptyList()) }
        fun reversedFor(id: Long) = reversedRows.getOrPut(id) { MutableStateFlow(emptyList()) }

        override fun observeStockTrackedItems(): Flow<List<CatalogItemEntity>> =
            if (throwOnObserveItems) flow { error("item observation failed") } else items

        override fun observeStockMicros(itemId: Long): Flow<Long> = stockFor(itemId)
        override fun observeMovements(itemId: Long): Flow<List<InventoryMovementEntity>> = movementsFor(itemId)
        override fun observeReversedMovementIds(itemId: Long): Flow<List<Long>> = reversedFor(itemId)

        override suspend fun recordMovement(movement: InventoryMovementEntity): InventoryMovementSaveResult {
            if (throwOnSave) error("save failed")
            if (awaitCancellationOnSave) awaitCancellation()
            savedMovement = movement
            return saveResult
        }

        override suspend fun reverseMovement(
            originalMovementId: Long,
            reversalId: Long,
            occurredAtEpochMillis: Long,
            note: String
        ): InventoryMovementReverseResult {
            if (throwOnReverse) error("reverse failed")
            if (awaitCancellationOnReverse) awaitCancellation()
            reversedMovementId = originalMovementId
            reversalId.also { this.reversalId = it }
            reversalTimestamp = occurredAtEpochMillis
            reversalNote = note
            return reverseResult
        }
    }
}
