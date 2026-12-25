package com.tarazara.app.catalog

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "catalog_categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class CatalogCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String
)

@Entity(
    tableName = "catalog_units",
    indices = [Index(value = ["name"], unique = true)]
)
data class CatalogUnitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String
)

fun normalizeCatalogOptionName(value: String): String =
    value.trim().replace(Regex("\\s+"), " ")
