package uk.co.siland.culvery.capability.shopping.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v2 (Plan 24): the tablet's copy of the Recipes list. The SQL must match schemas/…/2.json exactly. */
val SHOPPING_MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recipe` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, `changedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recipe_failure` (`id` TEXT NOT NULL, `why` TEXT NOT NULL, " +
                "`atMillis` INTEGER NOT NULL, `changedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recipe_state` (`slot` INTEGER NOT NULL, `listGone` INTEGER NOT NULL, " +
                "`lastReadMillis` INTEGER, PRIMARY KEY(`slot`))",
        )
    }
}

/** Every migration, oldest first: the database builder and the tests add these. */
val ALL_MIGRATIONS = arrayOf(SHOPPING_MIGRATION_1_2)
