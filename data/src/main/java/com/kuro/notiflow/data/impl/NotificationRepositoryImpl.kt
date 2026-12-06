package com.kuro.notiflow.data.impl

import androidx.paging.PagingData
import androidx.paging.map
import com.kuro.notiflow.data.data_source.bookmark.BookmarkRuleLocalDataSource
import com.kuro.notiflow.data.data_source.notification.NotificationLocalDataSource
import com.kuro.notiflow.data.data_source.entity.BookmarkRuleEntity
import com.kuro.notiflow.data.mapper.toDomain
import com.kuro.notiflow.data.mapper.toEntity
import com.kuro.notiflow.domain.Constants
import com.kuro.notiflow.domain.api.datastore.AppDataRepository
import com.kuro.notiflow.domain.api.notifications.NotificationRepository
import com.kuro.notiflow.domain.models.bookmark.BookmarkRuleMatchField
import com.kuro.notiflow.domain.models.bookmark.BookmarkRuleMatchType
import com.kuro.notiflow.domain.models.notifications.NotificationFilterMode
import com.kuro.notiflow.domain.models.notifications.NotificationFilterSettings
import com.kuro.notiflow.domain.models.notifications.NotificationListFilter
import com.kuro.notiflow.domain.models.notifications.NotificationModel
import com.kuro.notiflow.domain.models.notifications.NotificationStats
import com.kuro.notiflow.domain.models.notifications.PackageStats
import com.kuro.notiflow.domain.utils.AppLog
import com.kuro.notiflow.domain.utils.wrap
import com.kuro.notiflow.domain.utils.wrapFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class NotificationRepositoryImpl @Inject constructor(
    private val dataSource: NotificationLocalDataSource,
    private val bookmarkRuleDataSource: BookmarkRuleLocalDataSource,
    private val appDataRepository: AppDataRepository
) : NotificationRepository {
    companion object {
        private const val TAG = "NotificationRepositoryImpl"
        private const val TOP_PACKAGE_LIMIT = 5
    }

    /**
     * Insert a single [notification] if it passes the duplicate-filter rules described above.
     */
    override suspend fun addNotification(notification: NotificationModel) {
        AppLog.i(
            TAG,
            "addNotification pkg=${notification.packageName} time=${notification.postTime} " +
                "priority=${notification.priority}"
        )
        if (!allows(appDataRepository.notificationFilterSettings.first(), notification.packageName)) {
            return
        }
        val recent = dataSource.getRecentNotificationByPackage(
            notification.packageName,
            notification.postTime
        )
        val shouldInsert = when {
            recent == null -> true
            recent.text != notification.text -> true
            notification.postTime - recent.postTime >=
                Constants.Notifications.MIN_INSERT_INTERVAL_MILLIS -> true
            else -> false
        }
        if (!shouldInsert) return
        val bookmarkRules = bookmarkRuleDataSource.getEnabledRules()
        dataSource.addNotification(toAutoBookmarkEntity(notification, bookmarkRules))
    }

    override suspend fun addNotifications(
        notifications: List<NotificationModel>,
        applyPackageFilter: Boolean
    ) {
        AppLog.i(TAG, "addNotifications: ${notifications.size} filter=$applyPackageFilter")
        val targetNotifications = if (applyPackageFilter) {
            val notificationFilterSettings = appDataRepository.notificationFilterSettings.first()
            notifications.filter { notification ->
                allows(notificationFilterSettings, notification.packageName)
            }
        } else {
            notifications
        }
        if (targetNotifications.isEmpty()) return
        val bookmarkRules = bookmarkRuleDataSource.getEnabledRules()
        dataSource.addNotifications(
            targetNotifications.map { notification ->
                toAutoBookmarkEntity(notification, bookmarkRules)
            }
        )
    }

    override suspend fun getNotificationById(id: Long): Result<NotificationModel?> {
        AppLog.d(TAG, "getNotificationById: $id")
        return wrap { dataSource.getNotificationById(id)?.toDomain() }
    }

    override suspend fun getAllNotifications(): Result<List<NotificationModel>> = wrap {
        AppLog.d(TAG, "getAllNotifications")
        dataSource.getAllNotifications().map { it.toDomain() }
    }

    override fun fetchAllNotifications(
        query: String,
        filter: NotificationListFilter
    ): Flow<PagingData<NotificationModel>> {
        AppLog.d(TAG, "fetchAllNotifications query=${query.trim()}")
        return dataSource.fetchAllNotifications(query, filter).map { paging ->
            paging.map { it.toDomain() }
        }
    }

    override fun fetchBookmarkedNotifications(): Flow<PagingData<NotificationModel>> {
        AppLog.d(TAG, "fetchBookmarkedNotifications")
        return dataSource.fetchBookmarkedNotifications().map { paging -> paging.map { it.toDomain() } }
    }

    override fun fetchTopRecentNotifications(): Flow<List<PackageStats>> {
        AppLog.d(TAG, "fetchTopRecentNotifications")
        return combine(
            dataSource.fetchTopRecentNotifications(),
            appDataRepository.notificationFilterSettings
        ) { packageStats, settings ->
            val filteredStats = packageStats.filter { stats ->
                allows(settings, stats.packageName)
            }
            val totalCount = filteredStats.sumOf { it.count }
            if (totalCount == 0) {
                emptyList()
            } else {
                filteredStats
                    .sortedByDescending { it.count }
                    .take(TOP_PACKAGE_LIMIT)
                    .map { stats ->
                        stats.copy(
                            percentage = stats.count * 100.0 / totalCount
                        )
                    }
            }
        }
    }

    override fun getNotificationsStats(): Flow<Result<NotificationStats>> = wrapFlow {
        AppLog.d(TAG, "getNotificationsStats")
        dataSource.getNotificationsStats()
    }

    override suspend fun getNotificationsByPackage(pkg: String): Result<List<NotificationModel>> =
        wrap {
            AppLog.d(TAG, "getNotificationsByPackage: $pkg")
            dataSource.getNotificationsByPackage(pkg).map { it.toDomain() }
        }

    override suspend fun getDistinctPackageNames(): List<String> {
        return dataSource.getDistinctPackageNames()
    }

    override suspend fun deleteNotification(notification: NotificationModel) {
        AppLog.i(
            TAG,
            "deleteNotification id=${notification.id} pkg=${notification.packageName}"
        )
        dataSource.deleteNotification(notification.toEntity())
    }

    override suspend fun deleteNotificationById(id: Long) {
        AppLog.i(TAG, "deleteNotificationById id=$id")
        dataSource.deleteNotificationById(id)
    }

    override suspend fun deleteOlderThan(cutoffTime: Long) {
        AppLog.i(TAG, "deleteOlderThan cutoff=$cutoffTime")
        dataSource.deleteOlderThan(cutoffTime)
    }

    override suspend fun setBookmarked(id: Long, isBookmarked: Boolean) {
        AppLog.i(TAG, "setBookmarked id=$id value=$isBookmarked")
        dataSource.setBookmarked(id, isBookmarked)
    }

    override suspend fun setRead(id: Long, isRead: Boolean) {
        AppLog.i(TAG, "setRead id=$id value=$isRead")
        dataSource.setRead(id, isRead)
    }

    override suspend fun clearAll() {
        AppLog.i(TAG, "clearAll")
        dataSource.clearAll()
    }

    private fun allows(
        settings: NotificationFilterSettings,
        packageName: String
    ): Boolean {
        return when (settings.mode) {
            NotificationFilterMode.BLOCK_LIST -> packageName !in settings.packageNames
            NotificationFilterMode.ALLOW_LIST -> packageName in settings.packageNames
            NotificationFilterMode.ALLOW_ALL -> true
        }
    }

    private fun toAutoBookmarkEntity(
        notification: NotificationModel,
        rules: List<BookmarkRuleEntity>
    ) = notification.copy(
        isBookmarked = notification.isBookmarked || matchesAnyRule(notification, rules)
    ).toEntity()

    private fun matchesAnyRule(
        notification: NotificationModel,
        rules: List<BookmarkRuleEntity>
    ): Boolean {
        return rules.any { rule ->
            val packageMatches =
                rule.packageName.isNullOrBlank() || rule.packageName == notification.packageName
            packageMatches && matchesRuleKeyword(notification, rule)
        }
    }

    private fun matchesRuleKeyword(
        notification: NotificationModel,
        rule: BookmarkRuleEntity
    ): Boolean {
        // A package-only rule intentionally bookmarks every notification from that app.
        if (rule.keyword.isBlank()) return true

        val matchField = rule.matchField.toBookmarkRuleMatchField()
        val source = when (matchField) {
            BookmarkRuleMatchField.TITLE -> notification.title.orEmpty()
            BookmarkRuleMatchField.TEXT -> notification.text.orEmpty()
            else -> listOf(notification.title, notification.text).filterNotNull().joinToString("\n")
        }
        if (source.isBlank()) return false
        val candidate = source.lowercase()
        val keyword = rule.keyword.trim().lowercase()
        val matchType = rule.matchType.toBookmarkRuleMatchType()
        return when (matchType) {
            BookmarkRuleMatchType.EQUALS -> candidate == keyword
            BookmarkRuleMatchType.STARTS_WITH -> candidate.startsWith(keyword)
            else -> candidate.contains(keyword)
        }
    }

    private fun String.toBookmarkRuleMatchField(): BookmarkRuleMatchField {
        return runCatching { BookmarkRuleMatchField.valueOf(this) }
            .getOrDefault(BookmarkRuleMatchField.TITLE_OR_TEXT)
    }

    private fun String.toBookmarkRuleMatchType(): BookmarkRuleMatchType {
        return runCatching { BookmarkRuleMatchType.valueOf(this) }
            .getOrDefault(BookmarkRuleMatchType.CONTAINS)
    }
}
