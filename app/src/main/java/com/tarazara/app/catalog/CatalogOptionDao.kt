package com.tarazara.app.catalog

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogOptionDao {
    @Query("SELECT name FROM catalog_categories ORDER BY name COLLATE NOCASE ASC")
    fun observeCategories(): Flow<List<String>>

    @Query("SELECT name FROM catalog_units ORDER BY name COLLATE NOCASE ASC")
    fun observeUnits(): Flow<List<String>>

    @Query("INSERT OR IGNORE INTO catalog_categories(name) VALUES (:name)")
    suspend fun insertCategory(name: String)

    @Query("INSERT OR IGNORE INTO catalog_units(name) VALUES (:name)")
    suspend fun insertUnit(name: String)
}
