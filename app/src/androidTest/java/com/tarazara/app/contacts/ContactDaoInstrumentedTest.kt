package com.tarazara.app.contacts

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.data.TarazaraDatabase
import com.tarazara.app.documents.BusinessDocumentCreateResult
import com.tarazara.app.documents.BusinessDocumentEntity
import com.tarazara.app.documents.BusinessDocumentLineEntity
import com.tarazara.app.documents.BusinessDocumentType
import com.tarazara.app.catalog.CatalogItemEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactDaoInstrumentedTest {
    private fun contact(
        id: Long,
        name: String,
        type: ContactPersonType = ContactPersonType.NATURAL
    ) = ContactEntity(
        id = id,
        personType = type.name,
        displayName = name,
        mobile = "09120000000",
        createdAtEpochMillis = 100L,
        updatedAtEpochMillis = 100L
    )

    @Test
    fun contactCanHaveMultipleRolesAndSearchPreservesRoleLinks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.contactDao()
            assertEquals(
                ContactSaveResult.SAVED,
                dao.saveContact(contact(1L, "شرکت آزمایشی", ContactPersonType.LEGAL), setOf(ContactRole.CUSTOMER, ContactRole.SUPPLIER))
            )
            val saved = dao.observeContacts().first().single()
            assertEquals(ContactPersonType.LEGAL.name, saved.contact.personType)
            assertEquals(setOf("CUSTOMER", "SUPPLIER"), saved.roles.map { it.role }.toSet())
            assertEquals(1, dao.searchContacts("آزمایشی").first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun invalidContactOrEmptyRolesAreRejectedWithoutOverwritingExistingRoles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.contactDao()
            assertEquals(ContactSaveResult.SAVED, dao.saveContact(contact(2L, "مشتری"), setOf(ContactRole.CUSTOMER)))
            assertEquals(ContactSaveResult.INVALID_ROLES, dao.saveContact(contact(2L, "مشتری و تأمین‌کننده"), emptySet()))
            assertEquals(setOf("CUSTOMER"), dao.findRoles(2L).map { it.role }.toSet())
            assertEquals(ContactSaveResult.INVALID_CONTACT, dao.saveContact(contact(3L, " "), setOf(ContactRole.SUPPLIER)))
        } finally {
            db.close()
        }
    }

    @Test
    fun purchaseAndSaleDocumentsRequireSupplierAndCustomerRoles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            db.catalogItemDao().upsert(
                CatalogItemEntity(
                    id = 10L, name = "کالای آزمایشی", type = "NON_STOCK", category = "آزمایش",
                    sku = "CONTACT-10", barcode = "", unit = "عدد", purchasePrice = null,
                    salePrice = 100L, minimumStockAlert = null, isActive = true
                )
            )
            val contacts = db.contactDao()
            contacts.saveContact(contact(20L, "مشتری"), setOf(ContactRole.CUSTOMER))
            contacts.saveContact(contact(21L, "تأمین‌کننده"), setOf(ContactRole.SUPPLIER))
            val dao = db.businessDocumentDao()

            fun draft(id: Long, type: BusinessDocumentType, number: String, contactId: Long) =
                BusinessDocumentEntity(
                    id = id, documentType = type.name, documentNumber = number,
                    currencyCode = "TST", createdAtEpochMillis = 200L, contactId = contactId
                )
            fun line(documentId: Long) = BusinessDocumentLineEntity(
                id = documentId + 100L, documentId = documentId, catalogItemId = 10L,
                itemNameSnapshot = "کالای آزمایشی", unitSnapshot = "عدد",
                quantityMicros = 1_000_000L, unitPriceBaseUnits = 100L
            )

            assertEquals(
                BusinessDocumentCreateResult.CONTACT_ROLE_MISMATCH,
                dao.createDraft(draft(30L, BusinessDocumentType.SALE, "S-30", 21L), listOf(line(30L)))
            )
            assertEquals(
                BusinessDocumentCreateResult.CONTACT_ROLE_MISMATCH,
                dao.createDraft(draft(31L, BusinessDocumentType.PURCHASE, "P-31", 20L), listOf(line(31L)))
            )
            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                dao.createDraft(draft(32L, BusinessDocumentType.SALE, "S-32", 20L), listOf(line(32L)))
            )
            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                dao.createDraft(draft(33L, BusinessDocumentType.PURCHASE, "P-33", 21L), listOf(line(33L)))
            )
            assertTrue(dao.findDocument(32L)?.contactId == 20L)
            assertEquals("مشتری", dao.findDocument(32L)?.contactDisplayNameSnapshot)
            db.openHelper.writableDatabase.execSQL("UPDATE contacts SET display_name = ? WHERE id = ?", arrayOf<Any>("نام جدید مشتری", 20L))
            assertEquals("مشتری", dao.findDocument(32L)?.contactDisplayNameSnapshot)
        } finally {
            db.close()
        }
    }

    @Test
    fun observeContactsWithRoleReturnsOnlyActiveContactsWithRequestedRole() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = db.contactDao()
            dao.saveContact(contact(40L, "مشتری فعال"), setOf(ContactRole.CUSTOMER))
            dao.saveContact(contact(41L, "تأمین‌کننده فعال"), setOf(ContactRole.SUPPLIER))
            dao.saveContact(contact(42L, "شخص دو نقشی"), setOf(ContactRole.CUSTOMER, ContactRole.SUPPLIER))
            dao.saveContact(contact(43L, "مشتری غیرفعال"), setOf(ContactRole.CUSTOMER))
            dao.setActive(43L, false, 200L)

            val customers = dao.observeContactsWithRole(ContactRole.CUSTOMER.name).first()
            val suppliers = dao.observeContactsWithRole(ContactRole.SUPPLIER.name).first()
            assertEquals(setOf(40L, 42L), customers.map { it.contact.id }.toSet())
            assertEquals(setOf(41L, 42L), suppliers.map { it.contact.id }.toSet())
        } finally {
            db.close()
        }
    }
}
