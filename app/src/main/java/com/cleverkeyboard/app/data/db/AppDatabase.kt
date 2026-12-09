package com.cleverkeyboard.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.cleverkeyboard.app.data.db.dao.CustomThemeDao
import com.cleverkeyboard.app.data.db.dao.SavedSnippetDao
import com.cleverkeyboard.app.data.db.dao.UserDictionaryDao
import com.cleverkeyboard.app.data.db.dao.WordShortcutDao
import com.cleverkeyboard.app.data.db.entity.CustomThemeEntity
import com.cleverkeyboard.app.data.db.entity.SavedSnippetEntity
import com.cleverkeyboard.app.data.db.entity.UserDictionaryEntity
import com.cleverkeyboard.app.data.db.entity.WordShortcutEntity

@Database(
    entities = [
        UserDictionaryEntity::class,
        WordShortcutEntity::class,
        CustomThemeEntity::class,
        SavedSnippetEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userDictionaryDao(): UserDictionaryDao
    abstract fun wordShortcutDao(): WordShortcutDao
    abstract fun customThemeDao(): CustomThemeDao
    abstract fun savedSnippetDao(): SavedSnippetDao

    companion object {
        private const val DB_NAME = "clever_keyboard_database"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE custom_themes ADD COLUMN keyOpacity REAL NOT NULL DEFAULT 0.55")
                db.execSQL("ALTER TABLE custom_themes ADD COLUMN toolbarTextColor INTEGER")
                db.execSQL("ALTER TABLE custom_themes ADD COLUMN keyShape TEXT NOT NULL DEFAULT 'ROUNDED'")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
