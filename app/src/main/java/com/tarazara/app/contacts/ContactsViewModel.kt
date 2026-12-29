package com.tarazara.app.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ContactsUiState(
    val query: String = "",
    val contacts: List<ContactWithRoles> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val isSaving: Boolean = false,
    val saveResult: ContactSaveResult? = null,
    val saveFailed: Boolean = false,
    val actionFailed: Boolean = false
)

/** Screen state holder; Android Context and Room are deliberately absent. */
class ContactsViewModel(
    private val repository: ContactRepositoryContract
) : ViewModel() {
    private val _uiState = MutableStateFlow(ContactsUiState())
    val uiState: StateFlow<ContactsUiState> = _uiState.asStateFlow()
    private val queryFlow = MutableStateFlow("")

    init {
        viewModelScope.launch {
            queryFlow.collectLatest { query ->
                try {
                    repository.observeContacts(query).collect { contacts ->
                        _uiState.update {
                            it.copy(contacts = contacts, isLoading = false, loadFailed = false)
                        }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    _uiState.update { it.copy(isLoading = false, loadFailed = true) }
                }
            }
        }
    }

    fun setQuery(query: String) {
        _uiState.update { it.copy(query = query, isLoading = true, loadFailed = false) }
        queryFlow.value = query
    }

    fun save(contact: ContactEntity, roles: Set<ContactRole>) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveResult = null, saveFailed = false) }
            try {
                val result = repository.saveContact(contact, roles)
                _uiState.update { it.copy(isSaving = false, saveResult = result) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    fun setActive(contactId: Long, active: Boolean) {
        viewModelScope.launch {
            try {
                val updated = repository.setActive(contactId, active, System.currentTimeMillis())
                if (!updated) _uiState.update { it.copy(actionFailed = true) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(actionFailed = true) }
            }
        }
    }

    fun consumeSaveFeedback() {
        _uiState.update { it.copy(saveResult = null, saveFailed = false) }
    }

    fun consumeActionFeedback() {
        _uiState.update { it.copy(actionFailed = false) }
    }
}

class ContactsViewModelFactory(
    private val repository: ContactRepositoryContract
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(ContactsViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        return ContactsViewModel(repository) as T
    }
}
