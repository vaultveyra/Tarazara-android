package com.tarazara.app.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tarazara.app.catalog.CatalogItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class InventoryLedgerUiState(
    val items: List<CatalogItemEntity> = emptyList(),
    val selectedItemId: Long? = null,
    val stockMicros: Long = 0L,
    val movements: List<InventoryMovementEntity> = emptyList(),
    val reversedMovementIds: Set<Long> = emptySet(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isReversing: Boolean = false,
    val saveResult: InventoryMovementSaveResult? = null,
    val reverseResult: InventoryMovementReverseResult? = null,
    val loadFailed: Boolean = false,
    val actionFailed: Boolean = false
)

class InventoryLedgerViewModel(
    private val repository: InventoryRepositoryContract
) : ViewModel() {
    private val _uiState = MutableStateFlow(InventoryLedgerUiState())
    val uiState: StateFlow<InventoryLedgerUiState> = _uiState.asStateFlow()
    private var itemsObservationJob: Job? = null
    private var selectedItemObservationJob: Job? = null

    init {
        observeItems()
        observeSelectedItem(null)
    }

    private fun observeItems() {
        itemsObservationJob?.cancel()
        itemsObservationJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadFailed = false) }
            try {
                repository.observeStockTrackedItems().collect { items ->
                    _uiState.update { it.copy(items = items, isLoading = false, loadFailed = false) }
                    val selectedId = _uiState.value.selectedItemId
                    if (selectedId == null || items.none { it.id == selectedId }) {
                        selectItem(items.firstOrNull()?.id)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    private fun observeSelectedItem(itemId: Long?) {
        selectedItemObservationJob?.cancel()
        selectedItemObservationJob = viewModelScope.launch {
            if (itemId == null) {
                _uiState.update {
                    it.copy(
                        selectedItemId = null,
                        stockMicros = 0L,
                        movements = emptyList(),
                        reversedMovementIds = emptySet()
                    )
                }
                return@launch
            }
            try {
                combine(
                    repository.observeStockMicros(itemId),
                    repository.observeMovements(itemId),
                    repository.observeReversedMovementIds(itemId)
                ) { stock, movements, reversed ->
                    Triple(stock, movements, reversed.toSet())
                }.collect { (stock, movements, reversed) ->
                    _uiState.update {
                        it.copy(
                            selectedItemId = itemId,
                            stockMicros = stock,
                            movements = movements,
                            reversedMovementIds = reversed,
                            loadFailed = false
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(loadFailed = true) }
            }
        }
    }

    fun retryLoad() {
        observeItems()
        observeSelectedItem(_uiState.value.selectedItemId)
    }

    fun selectItem(id: Long?) {
        _uiState.update { it.copy(selectedItemId = id) }
        observeSelectedItem(id)
    }

    fun recordMovement(type: InventoryMovementType, quantityMicros: Long, note: String) {
        val itemId = _uiState.value.selectedItemId ?: return
        if (_uiState.value.isSaving || quantityMicros <= 0L) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveResult = null, actionFailed = false) }
            try {
                val result = repository.recordMovement(
                    InventoryMovementEntity(
                        id = newPositiveId(),
                        catalogItemId = itemId,
                        movementType = type.name,
                        quantityMicros = quantityMicros,
                        occurredAtEpochMillis = System.currentTimeMillis(),
                        note = note.trim()
                    )
                )
                _uiState.update { it.copy(saveResult = result) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(actionFailed = true) }
            } finally {
                _uiState.update { if (it.isSaving) it.copy(isSaving = false) else it }
            }
        }
    }

    fun reverseMovement(movementId: Long, note: String) {
        if (_uiState.value.isReversing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isReversing = true, reverseResult = null, actionFailed = false) }
            try {
                val result = repository.reverseMovement(
                    originalMovementId = movementId,
                    reversalId = newPositiveId(),
                    occurredAtEpochMillis = System.currentTimeMillis(),
                    note = note
                )
                _uiState.update { it.copy(reverseResult = result) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(actionFailed = true) }
            } finally {
                _uiState.update { if (it.isReversing) it.copy(isReversing = false) else it }
            }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(saveResult = null, reverseResult = null, actionFailed = false) }
    }

    private fun newPositiveId(): Long =
        (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L)
}

class InventoryLedgerViewModelFactory(
    private val repository: InventoryRepositoryContract
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(InventoryLedgerViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        return InventoryLedgerViewModel(repository) as T
    }
}
