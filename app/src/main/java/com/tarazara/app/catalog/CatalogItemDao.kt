package com.tarazara.app.catalog

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogItemDao {
    @Query("SELECT * FROM catalog_items ORDER BY id DESC")
    fun observeAll(): Flow<List<CatalogItemEntity>>

    @Upsert
    suspend fun upsert(item: CatalogItemEntity)
}
