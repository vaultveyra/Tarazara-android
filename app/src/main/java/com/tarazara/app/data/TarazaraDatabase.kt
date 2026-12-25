package com.tarazara.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.tarazara.app.catalog.CatalogItemDao
import com.tarazara.app.catalog.CatalogItemEntity
import com.tarazara.app.catalog.CatalogOptionDao
import com.tarazara.app.catalog.CatalogCategoryEntity
import com.tarazara.app.catalog.CatalogUnitEntity

@Database(
    entities = [CatalogItemEntity::class, CatalogCategoryEntity::class, CatalogUnitEntity::class],
    version = 2,
    exportSchema = true
)
abstract class TarazaraDatabase : RoomDatabase() {
    abstract fun catalogItemDao(): CatalogItemDao
    abstract fun catalogOptionDao(): CatalogOptionDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS catalog_categories (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_catalog_categories_name " +
                        "ON catalog_categories(name)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS catalog_units (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_catalog_units_name " +
                        "ON catalog_units(name)"
                )
            }
        }

        @Volatile
        private var instance: TarazaraDatabase? = null

        fun getInstance(context: Context): TarazaraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TarazaraDatabase::class.java,
                    "tarazara.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
