package com.kuro.notiflow.data.data_source.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kuro.notiflow.domain.Constants

@Entity(
    tableName = Constants.Database.NOTIFICATION_TABLE,
    indices = [
        Index(
            name = Constants.Database.INDEX_NOTIFICATION_PACKAGE_POST_TIME,
            value = [
                Constants.Database.COLUMN_NOTIFICATION_PACKAGE_NAME,
                Constants.Database.COLUMN_NOTIFICATION_POST_TIME
            ]
        ),
        Index(
            name = Constants.Database.INDEX_NOTIFICATION_POST_TIME,
            value = [Constants.Database.COLUMN_NOTIFICATION_POST_TIME]
        ),
        Index(
            name = Constants.Database.INDEX_NOTIFICATION_IS_BOOKMARKED,
            value = [Constants.Database.COLUMN_NOTIFICATION_IS_BOOKMARKED]
        ),
        Index(
            name = Constants.Database.INDEX_NOTIFICATION_IS_READ,
            value = [Constants.Database.COLUMN_NOTIFICATION_IS_READ]
        )
    ]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val title: String?,
    val text: String?,
    val subText: String?,
    val bigText: String?,
    val summaryText: String?,
    val infoText: String?,
    val textLines: List<String>?,
    val postTime: Long,
    val priority: Int,
    val category: String,
    val smallIconResId: Int?,
    val iconBase64: String?,
    val groupKey: String?,
    val channelId: String?,
    val isRead: Boolean,
    val isBookmarked: Boolean
)
