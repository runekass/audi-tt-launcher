package no.kasseth.ttlauncher.core.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds widget settings and turns the placeholder shortcut into the real one. */
val Migration1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE widgets ADD COLUMN config TEXT")
        db.execSQL("UPDATE widgets SET type = 'APP_SHORTCUT' WHERE type = 'SAMPLE_SHORTCUT'")
    }
}

val AllMigrations = arrayOf<Migration>(Migration1To2)
