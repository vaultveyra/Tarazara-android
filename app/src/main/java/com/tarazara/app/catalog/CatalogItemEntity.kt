package com.tarazara.app.catalog

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "catalog_items",
    indices = [
        Index(value = ["sku"]),
        Index(value = ["barcode"])
    ]
)
data class CatalogItemEntity(
    @PrimaryKey
    val id: Long,
    val name: String,
    val type: String,
    val category: String,
    val sku: String,
    val barcode: String,
    val unit: String,
    @ColumnInfo(name = "purchase_price")
    val purchasePrice: Long?,
    @ColumnInfo(name = "sale_price")
    val salePrice: Long,
    @ColumnInfo(name = "minimum_stock_alert")
    val minimumStockAlert: Long?,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
)

fun CatalogItemEntity.toDomain(): CatalogItem = CatalogItem(
    id = id,
    name = name,
    type = CatalogItemType.valueOf(type),
    category = category,
    sku = sku,
    barcode = barcode,
    unit = unit,
    purchasePrice = purchasePrice,
    salePrice = salePrice,
    minimumStockAlert = minimumStockAlert,
    isActive = isActive
)

fun CatalogItem.toEntity(): CatalogItemEntity = CatalogItemEntity(
    id = id,
    name = name,
    type = type.name,
    category = category,
    sku = sku,
    barcode = barcode,
    unit = unit,
    purchasePrice = purchasePrice,
    salePrice = salePrice,
    minimumStockAlert = minimumStockAlert,
    isActive = isActive
)
