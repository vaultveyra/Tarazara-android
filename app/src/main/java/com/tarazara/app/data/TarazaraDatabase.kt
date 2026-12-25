package com.tarazara.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.tarazara.app.catalog.CatalogItemDao
import com.tarazara.app.catalog.CatalogItemEntity

@Database(
    entities = [CatalogItemEntity::class],
    version = 1,
    exportSchema = true
)
abstract class TarazaraDatabase : RoomDatabase() {
    abstract fun catalogItemDao(): CatalogItemDao

    companion object {
        @Volatile
        private var instance: TarazaraDatabase? = null

        fun getInstance(context: Context): TarazaraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TarazaraDatabase::class.java,
                    "tarazara.db"
                ).build().also { instance = it }
            }
    }
}
