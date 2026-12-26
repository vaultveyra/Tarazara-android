package com.tarazara.app.documents

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.contacts.ContactEntity

enum class BusinessDocumentType { PURCHASE, SALE }
enum class BusinessDocumentStatus { DRAFT, POSTED }

@Entity(
    tableName = "business_documents",
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["document_type", "document_number"], unique = true),
        Index(value = ["contact_id"])
    ]
)
data class BusinessDocumentEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "document_type") val documentType: String,
    @ColumnInfo(name = "document_number") val documentNumber: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    val status: String = BusinessDocumentStatus.DRAFT.name,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "posted_at_epoch_millis") val postedAtEpochMillis: Long? = null,
    val note: String = "",
    @ColumnInfo(name = "contact_id") val contactId: Long? = null,
    @ColumnInfo(name = "contact_display_name_snapshot") val contactDisplayNameSnapshot: String? = null
)

@Entity(
    tableName = "business_document_lines",
    foreignKeys = [
        ForeignKey(
            entity = BusinessDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CatalogItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["catalog_item_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["document_id"]),
        Index(value = ["catalog_item_id"])
    ]
)
data class BusinessDocumentLineEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "document_id") val documentId: Long,
    @ColumnInfo(name = "catalog_item_id") val catalogItemId: Long,
    @ColumnInfo(name = "item_name_snapshot") val itemNameSnapshot: String,
    @ColumnInfo(name = "unit_snapshot") val unitSnapshot: String,
    @ColumnInfo(name = "quantity_micros") val quantityMicros: Long,
    @ColumnInfo(name = "unit_price_base_units") val unitPriceBaseUnits: Long
)
