package com.tarazara.app.contacts

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ContactPersonType { NATURAL, LEGAL }
enum class ContactRole { CUSTOMER, SUPPLIER, SELLER, OTHER }

@Entity(
    tableName = "contacts",
    indices = [
        Index(value = ["display_name"]),
        Index(value = ["mobile"]),
        Index(value = ["national_id"])
    ]
)
data class ContactEntity(
    @PrimaryKey val id: Long,
    @ColumnInfo(name = "person_type") val personType: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "company_name") val companyName: String? = null,
    @ColumnInfo(name = "representative_name") val representativeName: String? = null,
    @ColumnInfo(name = "national_id") val nationalId: String? = null,
    @ColumnInfo(name = "economic_code") val economicCode: String? = null,
    @ColumnInfo(name = "registration_number") val registrationNumber: String? = null,
    val phone: String? = null,
    val mobile: String? = null,
    val email: String? = null,
    val address: String? = null,
    @ColumnInfo(name = "postal_code") val postalCode: String? = null,
    val notes: String = "",
    @ColumnInfo(name = "credit_limit_base_units") val creditLimitBaseUnits: Long? = null,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "updated_at_epoch_millis") val updatedAtEpochMillis: Long
)

@Entity(
    tableName = "contact_roles",
    primaryKeys = ["contact_id", "role"],
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["role"])]
)
data class ContactRoleEntity(
    @ColumnInfo(name = "contact_id") val contactId: Long,
    val role: String
)
