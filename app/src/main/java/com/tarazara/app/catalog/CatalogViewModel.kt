package com.tarazara.app.catalog

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tarazara.app.TarazaraApplication
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogUiState(
    val items: List<CatalogItem> = emptyList(),
    val categories: List<String> = emptyList(),
    val units: List<String> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val saveResult: CatalogSaveResult? = null,
    val saveFailed: Boolean = false,
    val loadFailed: Boolean = false
)

/**
 * Screen-level state holder. It has no Android Context or database reference.
 * All persistence is delegated to the catalog repository contract.
 */
class CatalogViewModel(
    private val repository: CatalogRepositoryContract
) : ViewModel() {
    private val _uiState = MutableStateFlow(CatalogUiState())
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                combine(
                    repository.observeItems(),
                    repository.observeCategories(),
                    repository.observeUnits()
                ) { items, categories, units ->
                    Triple(items, categories, units)
                }.collect { (items, categories, units) ->
                    _uiState.update {
                        it.copy(
                            items = items,
                            categories = categories,
                            units = units,
                            isLoading = false,
                            loadFailed = false
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    fun save(item: CatalogItem) {
        if (_uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveResult = null, saveFailed = false) }
            try {
                val result = repository.save(item)
                _uiState.update { it.copy(isSaving = false, saveResult = result) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    fun consumeSaveFeedback() {
        _uiState.update { it.copy(saveResult = null, saveFailed = false) }
    }
}

class CatalogViewModelFactory(
    private val repository: CatalogRepositoryContract
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(CatalogViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        return CatalogViewModel(repository) as T
    }
}

@Composable
fun catalogViewModel(): CatalogViewModel {
    val application = LocalContext.current.applicationContext as TarazaraApplication
    return viewModel(factory = application.appContainer.catalogViewModelFactory)
}
