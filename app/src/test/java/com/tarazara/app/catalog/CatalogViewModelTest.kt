package com.tarazara.app.catalog

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeCatalogRepository

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeCatalogRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun exposesCatalogDataFromRepository() = runTest(dispatcher) {
        val expected = sampleItem()
        repository.items.value = listOf(expected)

        val viewModel = CatalogViewModel(repository)
        advanceUntilIdle()

        assertEquals(listOf(expected), viewModel.uiState.value.items)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(listOf("عمومی"), viewModel.uiState.value.categories)
    }

    @Test
    fun saveResultIsExposedAndCanBeConsumed() = runTest(dispatcher) {
        val viewModel = CatalogViewModel(repository)
        advanceUntilIdle()

        viewModel.save(sampleItem())
        advanceUntilIdle()

        assertEquals(CatalogSaveResult.SAVED, viewModel.uiState.value.saveResult)
        assertFalse(viewModel.uiState.value.isSaving)

        viewModel.consumeSaveFeedback()
        assertEquals(null, viewModel.uiState.value.saveResult)
        assertFalse(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun repositoryFailureBecomesUiStateInsteadOfCrashingScreen() = runTest(dispatcher) {
        repository.throwOnSave = true
        val viewModel = CatalogViewModel(repository)
        advanceUntilIdle()

        viewModel.save(sampleItem())
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.isSaving)
    }

    private fun sampleItem() = CatalogItem(
        id = 1L,
        name = "قلم",
        type = CatalogItemType.STOCK_TRACKED,
        category = "عمومی",
        sku = "PEN-1",
        barcode = "",
        unit = "عدد",
        purchasePrice = 10L,
        salePrice = 20L,
        minimumStockAlert = 2L,
        isActive = true
    )

    private class FakeCatalogRepository : CatalogRepositoryContract {
        val items = MutableStateFlow(emptyList<CatalogItem>())
        var throwOnSave: Boolean = false

        override fun observeItems(): Flow<List<CatalogItem>> = items
        override fun observeCategories(): Flow<List<String>> = MutableStateFlow(listOf("عمومی"))
        override fun observeUnits(): Flow<List<String>> = MutableStateFlow(listOf("عدد"))

        override suspend fun save(item: CatalogItem): CatalogSaveResult {
            if (throwOnSave) error("test failure")
            items.value = listOf(item)
            return CatalogSaveResult.SAVED
        }
    }
}
