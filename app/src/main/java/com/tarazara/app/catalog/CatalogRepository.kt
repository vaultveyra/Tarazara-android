package com.tarazara.app.catalog

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CatalogRepository(
    private val dao: CatalogItemDao,
    private val optionDao: CatalogOptionDao
) {
    fun observeItems(): Flow<List<CatalogItem>> =
        dao.observeAll().map { rows -> rows.map(CatalogItemEntity::toDomain) }

    fun observeCategories(): Flow<List<String>> = optionDao.observeCategories()

    fun observeUnits(): Flow<List<String>> = optionDao.observeUnits()

    suspend fun save(item: CatalogItem): CatalogSaveResult {
        val category = normalizeCatalogOptionName(item.category)
        val unit = normalizeCatalogOptionName(item.unit)
        val normalizedItem = item.copy(
            category = category,
            unit = unit,
            sku = normalizeCatalogSku(item.sku),
            barcode = normalizeCatalogBarcode(item.barcode)
        )
        val result = dao.upsertIfCodesAvailable(normalizedItem.toEntity())
        if (result == CatalogSaveResult.SAVED) {
            if (category.isNotEmpty()) optionDao.insertCategory(category)
            if (unit.isNotEmpty()) optionDao.insertUnit(unit)
        }
        return result
    }
}
