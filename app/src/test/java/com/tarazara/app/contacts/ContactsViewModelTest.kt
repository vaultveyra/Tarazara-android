package com.tarazara.app.contacts

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeContactRepository
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: ContactsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeContactRepository()
        store = ViewModelStore()
        viewModel = ViewModelProvider(
            store,
            ContactsViewModelFactory(repository)
        )[ContactsViewModel::class.java]
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun exposesContactsFromRepositoryAndFinishesLoading() = runTest(dispatcher) {
        val expected = contactWithRoles(1L, "مشتری آزمایشی")
        repository.contacts.value = listOf(expected)

        advanceUntilIdle()

        assertEquals(listOf(expected), viewModel.uiState.value.contacts)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.loadFailed)
    }

    @Test
    fun queryIsForwardedToRepositoryAndUpdatesUiState() = runTest(dispatcher) {
        viewModel.setQuery("تأمین‌کننده")
        advanceUntilIdle()

        assertEquals("تأمین‌کننده", viewModel.uiState.value.query)
        assertEquals(listOf("", "تأمین‌کننده"), repository.observedQueries)
    }

    @Test
    fun saveResultIsExposedAndCanBeConsumed() = runTest(dispatcher) {
        val contact = sampleContact(2L, "مشتری")
        repository.saveResult = ContactSaveResult.SAVED

        viewModel.save(contact, setOf(ContactRole.CUSTOMER))
        advanceUntilIdle()

        assertEquals(ContactSaveResult.SAVED, viewModel.uiState.value.saveResult)
        assertFalse(viewModel.uiState.value.isSaving)
        assertEquals(contact, repository.savedContact)
        assertEquals(setOf(ContactRole.CUSTOMER), repository.savedRoles)

        viewModel.consumeSaveFeedback()
        assertEquals(null, viewModel.uiState.value.saveResult)
        assertFalse(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun saveFailureIsReportedAndSavingFlagIsReset() = runTest(dispatcher) {
        repository.throwOnSave = true

        viewModel.save(sampleContact(3L, "تأمین‌کننده"), setOf(ContactRole.SUPPLIER))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun activeStateUpdateFailureIsExposedAndCanBeConsumed() = runTest(dispatcher) {
        repository.activeUpdateResult = false

        viewModel.setActive(4L, false)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.actionFailed)
        viewModel.consumeActionFeedback()
        assertFalse(viewModel.uiState.value.actionFailed)
        assertEquals(4L, repository.lastActiveContactId)
        assertEquals(false, repository.lastActiveValue)
    }

    @Test
    fun observationFailureIsReportedWithoutCrashingViewModel() = runTest(dispatcher) {
        repository.throwOnObserve = true

        val failingStore = ViewModelStore()
        try {
            val failingViewModel = ViewModelProvider(
                failingStore,
                ContactsViewModelFactory(repository)
            )[ContactsViewModel::class.java]
            advanceUntilIdle()

            assertTrue(failingViewModel.uiState.value.loadFailed)
            assertFalse(failingViewModel.uiState.value.isLoading)
        } finally {
            failingStore.clear()
        }
    }

    private fun sampleContact(id: Long, name: String) = ContactEntity(
        id = id,
        personType = ContactPersonType.NATURAL.name,
        displayName = name,
        mobile = "09120000000",
        createdAtEpochMillis = 100L,
        updatedAtEpochMillis = 100L
    )

    private fun contactWithRoles(id: Long, name: String) = ContactWithRoles(
        contact = sampleContact(id, name),
        roles = listOf(ContactRoleEntity(id, ContactRole.CUSTOMER.name))
    )

    private class FakeContactRepository : ContactRepositoryContract {
        val contacts = MutableStateFlow(emptyList<ContactWithRoles>())
        val observedQueries = mutableListOf<String>()
        var saveResult = ContactSaveResult.SAVED
        var throwOnSave = false
        var throwOnObserve = false
        var activeUpdateResult = true
        var savedContact: ContactEntity? = null
        var savedRoles: Set<ContactRole>? = null
        var lastActiveContactId: Long? = null
        var lastActiveValue: Boolean? = null

        override fun observeContacts(query: String): Flow<List<ContactWithRoles>> {
            observedQueries += query
            return if (throwOnObserve) flow { error("test observation failure") } else contacts
        }

        override suspend fun saveContact(
            contact: ContactEntity,
            roles: Set<ContactRole>
        ): ContactSaveResult {
            if (throwOnSave) error("test save failure")
            savedContact = contact
            savedRoles = roles
            return saveResult
        }

        override suspend fun setActive(
            contactId: Long,
            isActive: Boolean,
            updatedAtEpochMillis: Long
        ): Boolean {
            lastActiveContactId = contactId
            lastActiveValue = isActive
            return activeUpdateResult
        }
    }
}
