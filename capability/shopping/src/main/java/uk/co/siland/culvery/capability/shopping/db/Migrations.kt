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
            "CREATE TABLE IF NOT EXISTS `recipe_state` (`slot` INTEGER NOT NULL, `listGone` INTEGER NOT NULL, PRIMARY KEY(`slot`))",
        )
    }
}

/** v3 (Plan 24b): the photo kept for each recipe. The SQL must match schemas/…/3.json exactly. */
val SHOPPING_MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recipe_photo` (`id` TEXT NOT NULL, `link` TEXT NOT NULL, `kept` INTEGER NOT NULL, " +
                "`atMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/** v4 (Plan 24b §10.3): the recipes read from a page's text and not yet checked. The SQL must match schemas/…/4.json exactly. */
val SHOPPING_MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `recipe_unchecked` (`id` TEXT NOT NULL, `link` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

/** v5 (Plan 25): the recipes the house is cooking. The SQL must match schemas/…/5.json exactly. */
val SHOPPING_MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recipe_cooking` (`id` TEXT NOT NULL, `link` TEXT, `joinedAtMillis` INTEGER NOT NULL, " +
                "`keys` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/** Every migration, oldest first: the database builder and the tests add these. */
val ALL_MIGRATIONS = arrayOf(SHOPPING_MIGRATION_1_2, SHOPPING_MIGRATION_2_3, SHOPPING_MIGRATION_3_4, SHOPPING_MIGRATION_4_5)
