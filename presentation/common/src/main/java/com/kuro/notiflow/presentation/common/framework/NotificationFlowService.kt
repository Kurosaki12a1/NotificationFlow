package com.kuro.notiflow.presentation.common.framework

import android.app.Notification
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.annotation.StringRes
import com.kuro.notiflow.domain.api.datastore.AppDataRepository
import com.kuro.notiflow.domain.api.notifications.NotificationRepository
import com.kuro.notiflow.domain.models.notifications.NotificationFilterMode
import com.kuro.notiflow.domain.models.notifications.NotificationModel
import com.kuro.notiflow.domain.utils.AppLog
import com.kuro.notiflow.presentation.common.extensions.charSequenceToString
import dagger.hilt.android.AndroidEntryPoint
import jakarta.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.kuro.notiflow.presentation.common.R as CommonR

@AndroidEntryPoint
class NotificationFlowService : NotificationListenerService() {

    companion object {
        private const val TAG = "NotificationFlowService"
    }

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var appDataRepository: AppDataRepository

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        AppLog.e(TAG, "Unhandled error in NotificationFlowService coroutine", throwable)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    override fun onListenerConnected() {
        super.onListenerConnected()
        AppLog.i(TAG, "Notification listener connected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        super.onNotificationPosted(sbn, rankingMap)
        if (sbn == null) return
        val model = extractNotificationModel(sbn, rankingMap) ?: return
        scope.launch {
            try {
                if (!allowsPackage(model.packageName)) {
                    AppLog.d(TAG, "skipBlocked pkg=${model.packageName}")
                    return@launch
                }
                repository.addNotification(model)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                AppLog.e(TAG, "Failed to persist notification pkg=${model.packageName}", ex)
            }
        }
    }

    private fun extractNotificationModel(
        sbn: StatusBarNotification,
        rankingMap: RankingMap?
    ): NotificationModel? {
        return try {
            val notification = sbn.notification ?: return null
            val packageName = sbn.packageName ?: return null
            val priorityNotification = Ranking()
            rankingMap?.getRanking(sbn.key, priorityNotification)
            val extras = notification.extras
            val textLines = runCatching {
                extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.map { it.toString() }
            }.getOrNull()
            val smallIcon = notification.smallIcon
            val smallIconResId = if (smallIcon != null && smallIcon.type == Icon.TYPE_RESOURCE) {
                runCatching { smallIcon.resId }.getOrNull()
            } else {
                null
            }
            NotificationModel(
                packageName = packageName,
                title = extras?.charSequenceToString(Notification.EXTRA_TITLE).orEmpty(),
                text = extras?.charSequenceToString(Notification.EXTRA_TEXT).orEmpty(),
                subText = extras?.charSequenceToString(Notification.EXTRA_SUB_TEXT).orEmpty(),
                bigText = extras?.charSequenceToString(Notification.EXTRA_BIG_TEXT).orEmpty(),
                summaryText = extras?.charSequenceToString(Notification.EXTRA_SUMMARY_TEXT).orEmpty(),
                infoText = extras?.charSequenceToString(Notification.EXTRA_INFO_TEXT).orEmpty(),
                textLines = textLines,
                postTime = sbn.postTime,
                priority = priorityNotification.importance,
                category = getString(mapSystemCategory(notification.category)),
                smallIconResId = smallIconResId,
                iconBase64 = null,
                groupKey = sbn.groupKey,
                channelId = notification.channelId,
                isRead = false,
                isBookmarked = false
            )
        } catch (ex: Exception) {
            AppLog.e(TAG, "Failed to extract notification pkg=${sbn.packageName}", ex)
            null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        AppLog.i(TAG, "Notification listener destroyed")
        scope.cancel()
    }

    @StringRes
    private fun mapSystemCategory(category: String?): Int = when (category) {
        Notification.CATEGORY_CALL -> CommonR.string.notification_category_call
        Notification.CATEGORY_MESSAGE -> CommonR.string.notification_category_message
        Notification.CATEGORY_EMAIL -> CommonR.string.notification_category_email
        Notification.CATEGORY_EVENT -> CommonR.string.notification_category_event
        Notification.CATEGORY_REMINDER -> CommonR.string.notification_category_reminder
        Notification.CATEGORY_ALARM -> CommonR.string.notification_category_alarm
        Notification.CATEGORY_NAVIGATION -> CommonR.string.notification_category_navigation
        Notification.CATEGORY_TRANSPORT -> CommonR.string.notification_category_transport
        Notification.CATEGORY_PROGRESS -> CommonR.string.notification_category_progress
        Notification.CATEGORY_PROMO -> CommonR.string.notification_category_promo
        Notification.CATEGORY_SERVICE -> CommonR.string.notification_category_service
        Notification.CATEGORY_SOCIAL -> CommonR.string.notification_category_social
        Notification.CATEGORY_ERROR -> CommonR.string.notification_category_error
        Notification.CATEGORY_SYSTEM -> CommonR.string.notification_category_system
        Notification.CATEGORY_RECOMMENDATION -> CommonR.string.notification_category_recommendation
        Notification.CATEGORY_STATUS -> CommonR.string.notification_category_status
        else -> CommonR.string.notification_category_other
    }

    private suspend fun allowsPackage(packageName: String): Boolean {
        val settings = appDataRepository.notificationFilterSettings.first()
        return when (settings.mode) {
            NotificationFilterMode.BLOCK_LIST -> packageName !in settings.packageNames
            NotificationFilterMode.ALLOW_LIST -> packageName in settings.packageNames
            NotificationFilterMode.ALLOW_ALL -> true
        }
    }
}
