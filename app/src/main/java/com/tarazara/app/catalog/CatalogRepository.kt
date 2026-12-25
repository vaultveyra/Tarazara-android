package com.tarazara.app.catalog

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CatalogRepository(
    private val dao: CatalogItemDao
) {
    fun observeItems(): Flow<List<CatalogItem>> =
        dao.observeAll().map { rows -> rows.map(CatalogItemEntity::toDomain) }

    suspend fun save(item: CatalogItem) {
        dao.upsert(item.toEntity())
    }
}
