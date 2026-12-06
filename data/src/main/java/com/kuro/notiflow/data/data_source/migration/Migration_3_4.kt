package com.kuro.notiflow.data.data_source.migration

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.kuro.notiflow.domain.Constants

val Migration_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `${Constants.Database.INDEX_NOTIFICATION_PACKAGE_POST_TIME}` " +
                "ON `${Constants.Database.NOTIFICATION_TABLE}` " +
                "(`${Constants.Database.COLUMN_NOTIFICATION_PACKAGE_NAME}`, `${Constants.Database.COLUMN_NOTIFICATION_POST_TIME}`)"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `${Constants.Database.INDEX_NOTIFICATION_POST_TIME}` " +
                "ON `${Constants.Database.NOTIFICATION_TABLE}` " +
                "(`${Constants.Database.COLUMN_NOTIFICATION_POST_TIME}`)"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `${Constants.Database.INDEX_NOTIFICATION_IS_BOOKMARKED}` " +
                "ON `${Constants.Database.NOTIFICATION_TABLE}` " +
                "(`${Constants.Database.COLUMN_NOTIFICATION_IS_BOOKMARKED}`)"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `${Constants.Database.INDEX_NOTIFICATION_IS_READ}` " +
                "ON `${Constants.Database.NOTIFICATION_TABLE}` " +
                "(`${Constants.Database.COLUMN_NOTIFICATION_IS_READ}`)"
        )
    }
}
