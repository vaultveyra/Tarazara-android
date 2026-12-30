package com.tarazara.app.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tarazara.app.catalog.CatalogItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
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
    private val selectedId = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch {
            try {
                repository.observeStockTrackedItems().collect { items ->
                    _uiState.update { it.copy(items = items, isLoading = false, loadFailed = false) }
                    val current = selectedId.value
                    if (current == null || items.none { it.id == current }) {
                        selectedId.value = items.firstOrNull()?.id
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
        viewModelScope.launch {
            selectedId.collectLatest { id ->
                if (id == null) {
                    _uiState.update { it.copy(selectedItemId = null, stockMicros = 0L, movements = emptyList(), reversedMovementIds = emptySet()) }
                } else {
                    try {
                        combine(
                            repository.observeStockMicros(id),
                            repository.observeMovements(id),
                            repository.observeReversedMovementIds(id)
                        ) { stock, movements, reversed -> Triple(stock, movements, reversed.toSet()) }
                            .collect { (stock, movements, reversed) ->
                                _uiState.update { it.copy(selectedItemId = id, stockMicros = stock, movements = movements, reversedMovementIds = reversed) }
                            }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        _uiState.update { it.copy(loadFailed = true) }
                    }
                }
            }
        }
    }

    fun selectItem(id: Long) { selectedId.value = id }

    fun recordMovement(type: InventoryMovementType, quantityMicros: Long, note: String) {
        val itemId = _uiState.value.selectedItemId ?: return
        if (_uiState.value.isSaving || quantityMicros <= 0L) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveResult = null, actionFailed = false) }
            try {
                val result = repository.recordMovement(
                    InventoryMovementEntity(
                        id = UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE,
                        catalogItemId = itemId,
                        movementType = type.name,
                        quantityMicros = quantityMicros,
                        occurredAtEpochMillis = System.currentTimeMillis(),
                        note = note.trim()
                    )
                )
                _uiState.update { it.copy(isSaving = false, saveResult = result) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(isSaving = false, actionFailed = true) }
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
                    reversalId = UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE,
                    occurredAtEpochMillis = System.currentTimeMillis(),
                    note = note
                )
                _uiState.update { it.copy(isReversing = false, reverseResult = result) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(isReversing = false, actionFailed = true) }
            }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(saveResult = null, reverseResult = null, actionFailed = false) }
    }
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
