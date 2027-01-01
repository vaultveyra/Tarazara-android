package com.tarazara.app.contacts

import kotlinx.coroutines.flow.Flow

interface ContactRepositoryContract {
    fun observeContacts(query: String): Flow<List<ContactWithRoles>>
    suspend fun saveContact(contact: ContactEntity, roles: Set<ContactRole>): ContactSaveResult
    suspend fun setActive(contactId: Long, isActive: Boolean, updatedAtEpochMillis: Long): Boolean
}

/** Keeps Room access and persistence details outside Compose UI. */
class ContactRepository(
    private val dao: ContactDao
) : ContactRepositoryContract {
    override fun observeContacts(query: String): Flow<List<ContactWithRoles>> =
        dao.searchContacts(query.trim(), includeInactive = true)

    override suspend fun saveContact(
        contact: ContactEntity,
        roles: Set<ContactRole>
    ): ContactSaveResult = dao.saveContact(contact, roles)

    override suspend fun setActive(
        contactId: Long,
        isActive: Boolean,
        updatedAtEpochMillis: Long
    ): Boolean = dao.setActive(contactId, isActive, updatedAtEpochMillis) == 1
}
