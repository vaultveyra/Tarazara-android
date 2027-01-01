package com.tarazara.app.finance

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.contacts.ContactEntity
import com.tarazara.app.contacts.ContactPersonType
import com.tarazara.app.contacts.ContactRole
import com.tarazara.app.documents.BusinessDocumentCreateResult
import com.tarazara.app.documents.BusinessDocumentEntity
import com.tarazara.app.documents.BusinessDocumentLineEntity
import com.tarazara.app.documents.BusinessDocumentPostResult
import com.tarazara.app.documents.BusinessDocumentType
import com.tarazara.app.data.TarazaraDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinancialTransactionDaoInstrumentedTest {
    private fun contact(id: Long, name: String) = ContactEntity(
        id = id,
        personType = ContactPersonType.NATURAL.name,
        displayName = name,
        createdAtEpochMillis = 100L,
        updatedAtEpochMillis = 100L
    )

    private fun transaction(
        id: Long,
        type: FinancialTransactionType = FinancialTransactionType.CUSTOMER_RECEIPT,
        contactId: Long? = 10L,
        documentId: Long? = null,
        amount: Long = 500L
    ) = FinancialTransactionEntity(
        id = id,
        transactionType = type.name,
        paymentMethod = FinancialPaymentMethod.CASH.name,
        amountBaseUnits = amount,
        currencyCode = "TST",
        occurredAtEpochMillis = 200L,
        createdAtEpochMillis = 200L,
        contactId = contactId,
        documentId = documentId
    )

    @Test
    fun receiptStoresSnapshotsAndReversalIsAppendOnlyAndUnique() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val contacts = db.contactDao()
            contacts.saveContact(contact(10L, "مشتری اول"), setOf(ContactRole.CUSTOMER))
            val dao = db.financialTransactionDao()

            assertEquals(FinancialTransactionSaveResult.SAVED, dao.recordTransaction(transaction(100L)))
            assertEquals("مشتری اول", dao.findTransaction(100L)?.contactDisplayNameSnapshot)
            assertEquals(500L, dao.getContactNetCashEffect(10L, "TST"))

            assertEquals(
                FinancialTransactionSaveResult.SAVED,
                dao.reverseTransaction(100L, 101L, 300L, 300L, "اصلاح دریافت")
            )
            assertEquals(500L, dao.findTransaction(100L)?.amountBaseUnits)
            assertEquals(500L, dao.findTransaction(101L)?.amountBaseUnits)
            assertEquals(100L, dao.findTransaction(101L)?.reversalOfTransactionId)
            assertEquals(0L, dao.getContactNetCashEffect(10L, "TST"))
            assertEquals(
                FinancialTransactionSaveResult.ORIGINAL_ALREADY_REVERSED,
                dao.reverseTransaction(100L, 102L, 400L, 400L, "برگشت تکراری")
            )
            assertEquals(2, dao.observeTransactionsForContact(10L).first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun customerReceiptRequiresActiveCustomerAndValidPostedSalesDocument() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val contacts = db.contactDao()
            contacts.saveContact(contact(10L, "مشتری"), setOf(ContactRole.CUSTOMER))
            contacts.saveContact(contact(11L, "تأمین‌کننده"), setOf(ContactRole.SUPPLIER))
            db.catalogItemDao().upsert(
                CatalogItemEntity(
                    id = 20L, name = "خدمت", type = "SERVICE", category = "عمومی",
                    sku = "FIN-20", barcode = "", unit = "عدد", purchasePrice = null,
                    salePrice = 500L, minimumStockAlert = null, isActive = true
                )
            )
            val docs = db.businessDocumentDao()
            assertEquals(
                BusinessDocumentCreateResult.SAVED,
                docs.createDraft(
                    BusinessDocumentEntity(
                        id = 30L, documentType = BusinessDocumentType.SALE.name,
                        documentNumber = "SALE-30", currencyCode = "TST",
                        createdAtEpochMillis = 150L, contactId = 10L
                    ),
                    listOf(
                        BusinessDocumentLineEntity(
                            id = 31L, documentId = 30L, catalogItemId = 20L,
                            itemNameSnapshot = "خدمت", unitSnapshot = "عدد",
                            quantityMicros = 1_000_000L, unitPriceBaseUnits = 500L
                        )
                    )
                )
            )
            val dao = db.financialTransactionDao()
            assertEquals(
                FinancialTransactionSaveResult.CONTACT_ROLE_MISMATCH,
                dao.recordTransaction(transaction(40L, contactId = 11L))
            )
            assertEquals(
                FinancialTransactionSaveResult.DOCUMENT_NOT_POSTED,
                dao.recordTransaction(transaction(41L, documentId = 30L))
            )
            assertEquals(BusinessDocumentPostResult.POSTED, docs.postDocument(30L, 160L))
            assertEquals(FinancialTransactionSaveResult.SAVED, dao.recordTransaction(transaction(42L, documentId = 30L)))
            assertEquals("SALE-30", dao.findTransaction(42L)?.documentNumberSnapshot)
            assertNotNull(dao.findTransaction(42L)?.contactDisplayNameSnapshot)
        } finally {
            db.close()
        }
    }

    @Test
    fun invalidAmountsAndInactiveContactsAreRejected() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val contacts = db.contactDao()
            contacts.saveContact(contact(10L, "مشتری"), setOf(ContactRole.CUSTOMER))
            val dao = db.financialTransactionDao()
            assertEquals(
                FinancialTransactionSaveResult.INVALID_TRANSACTION,
                dao.recordTransaction(transaction(50L, amount = 0L))
            )
            contacts.setActive(10L, false, 300L)
            assertEquals(
                FinancialTransactionSaveResult.CONTACT_INACTIVE,
                dao.recordTransaction(transaction(51L))
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun invoiceAllocationsSupportPartialMultiInvoiceAndReverseWithoutMutation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TarazaraDatabase::class.java).allowMainThreadQueries().build()
        try {
            db.contactDao().saveContact(contact(10L, "مشتری"), setOf(ContactRole.CUSTOMER))
            db.catalogItemDao().upsert(CatalogItemEntity(
                id = 20L, name = "خدمت", type = "SERVICE", category = "عمومی", sku = "ALLOC-20",
                barcode = "", unit = "عدد", purchasePrice = null, salePrice = 500L,
                minimumStockAlert = null, isActive = true
            ))
            val docs = db.businessDocumentDao()
            for (documentId in listOf(30L, 40L)) {
                assertEquals(BusinessDocumentCreateResult.SAVED, docs.createDraft(
                    BusinessDocumentEntity(
                        id = documentId, documentType = BusinessDocumentType.SALE.name,
                        documentNumber = "SALE-$documentId", currencyCode = "TST",
                        createdAtEpochMillis = 150L, contactId = 10L
                    ),
                    listOf(BusinessDocumentLineEntity(
                        id = documentId + 1L, documentId = documentId, catalogItemId = 20L,
                        itemNameSnapshot = "خدمت", unitSnapshot = "عدد",
                        quantityMicros = 1_000_000L, unitPriceBaseUnits = 500L
                    ))
                ))
                assertEquals(BusinessDocumentPostResult.POSTED, docs.postDocument(documentId, 160L))
            }
            val dao = db.financialTransactionDao()
            assertEquals(FinancialTransactionSaveResult.SAVED, dao.recordTransaction(transaction(50L, amount = 800L)))
            fun alloc(id: Long, tx: Long, doc: Long, amount: Long) = FinancialTransactionAllocationEntity(
                id = id, transactionId = tx, documentId = doc, amountBaseUnits = amount,
                currencyCode = "TST", createdAtEpochMillis = 220L
            )
            assertEquals(FinancialTransactionSaveResult.SAVED, dao.allocateToDocument(alloc(60L, 50L, 30L, 300L)))
            assertEquals(FinancialTransactionSaveResult.SAVED, dao.allocateToDocument(alloc(61L, 50L, 40L, 400L)))
            val initialBalances = dao.observeDocumentAllocationBalances().first().associate {
                it.documentId to it.allocatedAmountBaseUnits
            }
            assertEquals(300L, initialBalances[30L])
            assertEquals(400L, initialBalances[40L])
            assertEquals(FinancialTransactionSaveResult.ALLOCATION_EXCEEDS_TRANSACTION,
                dao.allocateToDocument(alloc(62L, 50L, 30L, 200L)))
            assertEquals(FinancialTransactionSaveResult.SAVED, dao.recordTransaction(transaction(70L, amount = 300L)))
            val rejected = runCatching {
                dao.recordTransactionWithAllocations(
                    transaction(80L, amount = 300L),
                    listOf(alloc(81L, 80L, 30L, 201L))
                )
            }.exceptionOrNull()
            assertEquals(
                FinancialTransactionSaveResult.DOCUMENT_ALREADY_FULLY_ALLOCATED,
                (rejected as FinancialTransactionRejectedException).result
            )
            assertEquals(null, dao.findTransaction(80L))
            assertEquals(FinancialTransactionSaveResult.DOCUMENT_ALREADY_FULLY_ALLOCATED,
                dao.allocateToDocument(alloc(71L, 70L, 30L, 201L)))
            assertEquals(FinancialTransactionSaveResult.SAVED, dao.reverseTransaction(50L, 51L, 300L, 300L, "برگشت دریافت"))
            assertEquals(0L, dao.getDocumentAllocatedAmount(30L))
            assertEquals(0L, dao.getDocumentAllocatedAmount(40L))
            val reversedBalances = dao.observeDocumentAllocationBalances().first().associate {
                it.documentId to it.allocatedAmountBaseUnits
            }
            assertEquals(0L, reversedBalances[30L])
            assertEquals(0L, reversedBalances[40L])
            assertEquals(300L, dao.findAllocation(60L)?.amountBaseUnits)
        } finally { db.close() }
    }

}
