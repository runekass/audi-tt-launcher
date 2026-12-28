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

/**
 * Gives every page a profile. Existing pages go to a first profile, which the user can rename.
 * SQLite cannot add a required foreign key to a table, so `pages` is rebuilt. Room enforces foreign
 * keys only after migrating, so dropping the old table does not delete the widgets.
 */
val Migration2To3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE profiles (id TEXT NOT NULL, name TEXT NOT NULL, position INTEGER NOT NULL, " +
                "isGuest INTEGER NOT NULL, PRIMARY KEY(id))",
        )
        db.execSQL(
            "CREATE TABLE profile_phones (profileId TEXT NOT NULL, phoneId TEXT NOT NULL, phoneName TEXT NOT NULL, " +
                "PRIMARY KEY(profileId, phoneId), " +
                "FOREIGN KEY(profileId) REFERENCES profiles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("INSERT INTO profiles VALUES ('driver', 'Driver', 0, 0), ('guest', 'Guest', 0, 1)")
        db.execSQL(
            "CREATE TABLE pages_new (id TEXT NOT NULL, profileId TEXT NOT NULL, name TEXT NOT NULL, " +
                "position INTEGER NOT NULL, gridColumns INTEGER NOT NULL, gridRows INTEGER NOT NULL, PRIMARY KEY(id), " +
                "FOREIGN KEY(profileId) REFERENCES profiles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL(
            "INSERT INTO pages_new (id, profileId, name, position, gridColumns, gridRows) " +
                "SELECT id, 'driver', name, position, gridColumns, gridRows FROM pages",
        )
        db.execSQL("DROP TABLE pages")
        db.execSQL("ALTER TABLE pages_new RENAME TO pages")
        db.execSQL("CREATE INDEX index_pages_profileId ON pages (profileId)")
    }
}

/** Adds what each phone is used for. Phones linked earlier get both. */
val Migration3To4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE profile_phones ADD COLUMN calls INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE profile_phones ADD COLUMN music INTEGER NOT NULL DEFAULT 1")
    }
}

/** Gives every profile a theme, starting with the look they already had. */
val Migration4To5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE profiles ADD COLUMN theme TEXT NOT NULL DEFAULT 'NEUTRAL'")
    }
}

/** Adds each profile's choice of navigation and video apps. */
val Migration5To6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE profile_hub_apps (profileId TEXT NOT NULL, hub TEXT NOT NULL, packageName TEXT NOT NULL, " +
                "shown INTEGER NOT NULL, PRIMARY KEY(profileId, hub, packageName), " +
                "FOREIGN KEY(profileId) REFERENCES profiles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
    }
}

/** Adds radio favourites and the last station per profile, and turns the sample radio into the real one. */
val Migration6To7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE profiles ADD COLUMN lastStationId TEXT")
        db.execSQL(
            "CREATE TABLE radio_favorites (profileId TEXT NOT NULL, stationId TEXT NOT NULL, position INTEGER NOT NULL, " +
                "PRIMARY KEY(profileId, stationId), " +
                "FOREIGN KEY(profileId) REFERENCES profiles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("UPDATE widgets SET type = 'RADIO' WHERE type = 'SAMPLE_RADIO'")
    }
}

/** Adds each profile's choice to step through the favourites only. Off for existing profiles. */
val Migration7To8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE profiles ADD COLUMN radioFavoritesOnly INTEGER NOT NULL DEFAULT 0")
    }
}

/** Adds the podcast shows each profile follows, and how far each episode has been heard. */
val Migration8To9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE podcast_follows (profileId TEXT NOT NULL, showId TEXT NOT NULL, position INTEGER NOT NULL, " +
                "PRIMARY KEY(profileId, showId), " +
                "FOREIGN KEY(profileId) REFERENCES profiles(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL(
            "CREATE TABLE episode_progress (episodeId TEXT NOT NULL, showId TEXT NOT NULL, positionMs INTEGER NOT NULL, " +
                "durationMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(episodeId))",
        )
    }
}

/** Keeps the title of each followed show, so shows found by searching can be listed. Empty for existing rows. */
val Migration9To10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE podcast_follows ADD COLUMN title TEXT NOT NULL DEFAULT ''")
    }
}

/**
 * Adds the stations Rune saves from the directory and the built-in ones he hides. Only new tables: nothing
 * saved before is changed, and every built-in station stays visible.
 */
val Migration10To11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS added_stations (id TEXT NOT NULL, name TEXT NOT NULL, streamUrl TEXT NOT NULL, " +
                "logoUrl TEXT, resolveOnPlay INTEGER NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(id))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS hidden_stations (stationId TEXT NOT NULL, PRIMARY KEY(stationId))")
    }
}

val AllMigrations = arrayOf<Migration>(
    Migration1To2,
    Migration2To3,
    Migration3To4,
    Migration4To5,
    Migration5To6,
    Migration6To7,
    Migration7To8,
    Migration8To9,
    Migration9To10,
    Migration10To11,
)
