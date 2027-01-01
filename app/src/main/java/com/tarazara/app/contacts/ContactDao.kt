package com.tarazara.app.contacts

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

enum class ContactSaveResult { SAVED, INVALID_CONTACT, INVALID_ROLES, NOT_FOUND }

data class ContactWithRoles(
    @Embedded val contact: ContactEntity,
    @Relation(parentColumn = "id", entityColumn = "contact_id")
    val roles: List<ContactRoleEntity>
)

@Dao
interface ContactDao {
    @Transaction
    @Query("SELECT * FROM contacts WHERE (:includeInactive = 1 OR is_active = 1) ORDER BY display_name COLLATE NOCASE, id")
    fun observeContacts(includeInactive: Boolean = false): Flow<List<ContactWithRoles>>

    @Transaction
    @Query(
        "SELECT contacts.* FROM contacts " +
            "INNER JOIN contact_roles ON contact_roles.contact_id = contacts.id " +
            "WHERE contacts.is_active = 1 AND contact_roles.role = :role " +
            "ORDER BY contacts.display_name COLLATE NOCASE, contacts.id"
    )
    fun observeContactsWithRole(role: String): Flow<List<ContactWithRoles>>

    @Transaction
    @Query(
        "SELECT * FROM contacts " +
            "WHERE (:includeInactive = 1 OR is_active = 1) " +
            "AND (display_name LIKE '%' || :query || '%' " +
            "OR COALESCE(company_name, '') LIKE '%' || :query || '%' " +
            "OR COALESCE(mobile, '') LIKE '%' || :query || '%' " +
            "OR COALESCE(phone, '') LIKE '%' || :query || '%' " +
            "OR COALESCE(national_id, '') LIKE '%' || :query || '%') " +
            "ORDER BY display_name COLLATE NOCASE, id"
    )
    fun searchContacts(query: String, includeInactive: Boolean = false): Flow<List<ContactWithRoles>>

    @Query("SELECT * FROM contacts WHERE id = :contactId LIMIT 1")
    suspend fun findContact(contactId: Long): ContactEntity?

    @Query("SELECT * FROM contact_roles WHERE contact_id = :contactId ORDER BY role")
    suspend fun findRoles(contactId: Long): List<ContactRoleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertContact(contact: ContactEntity)

    @Update
    suspend fun updateContact(contact: ContactEntity): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRoles(roles: List<ContactRoleEntity>)

    @Query("DELETE FROM contact_roles WHERE contact_id = :contactId")
    suspend fun deleteRoles(contactId: Long)

    @Query("UPDATE contacts SET is_active = :isActive, updated_at_epoch_millis = :updatedAt WHERE id = :contactId")
    suspend fun setActive(contactId: Long, isActive: Boolean, updatedAt: Long): Int

    @Transaction
    suspend fun saveContact(contact: ContactEntity, roles: Set<ContactRole>): ContactSaveResult {
        val personType = runCatching { ContactPersonType.valueOf(contact.personType) }.getOrNull()
            ?: return ContactSaveResult.INVALID_CONTACT
        if (
            contact.id <= 0L ||
            contact.displayName.isBlank() ||
            contact.createdAtEpochMillis <= 0L ||
            contact.updatedAtEpochMillis <= 0L ||
            contact.updatedAtEpochMillis < contact.createdAtEpochMillis ||
            (contact.creditLimitBaseUnits != null && contact.creditLimitBaseUnits < 0L)
        ) return ContactSaveResult.INVALID_CONTACT
        if (roles.isEmpty()) return ContactSaveResult.INVALID_ROLES
        if (personType == ContactPersonType.LEGAL && contact.displayName.isBlank()) {
            return ContactSaveResult.INVALID_CONTACT
        }

        val normalized = contact.copy(
            personType = personType.name,
            displayName = contact.displayName.trim(),
            companyName = contact.companyName?.trim()?.takeIf { it.isNotEmpty() },
            representativeName = contact.representativeName?.trim()?.takeIf { it.isNotEmpty() },
            nationalId = contact.nationalId?.trim()?.takeIf { it.isNotEmpty() },
            economicCode = contact.economicCode?.trim()?.takeIf { it.isNotEmpty() },
            registrationNumber = contact.registrationNumber?.trim()?.takeIf { it.isNotEmpty() },
            phone = contact.phone?.trim()?.takeIf { it.isNotEmpty() },
            mobile = contact.mobile?.trim()?.takeIf { it.isNotEmpty() },
            email = contact.email?.trim()?.takeIf { it.isNotEmpty() },
            address = contact.address?.trim()?.takeIf { it.isNotEmpty() },
            postalCode = contact.postalCode?.trim()?.takeIf { it.isNotEmpty() },
            notes = contact.notes.trim()
        )

        val existing = findContact(contact.id)
        if (existing == null) {
            insertContact(normalized)
        } else {
            if (updateContact(normalized) != 1) return ContactSaveResult.NOT_FOUND
        }
        deleteRoles(contact.id)
        insertRoles(roles.map { ContactRoleEntity(contact.id, it.name) })
        return ContactSaveResult.SAVED
    }
}
