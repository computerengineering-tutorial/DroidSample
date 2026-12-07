package com.example.droidsample.systempro

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bound [NotificationListenerService] implementation for inspecting active/snoozed notifications,
 * `Ranking` metadata, interruption filters, and listener hints.
 */
class AppNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        refreshFromService("onListenerConnected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (activeInstance === this) {
            activeInstance = null
        }
        _listenerStatus.value = _listenerStatus.value.copy(
            isConnected = false,
            lastEvent = "onListenerDisconnected"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        refreshFromService("Posted: ${sbn?.packageName ?: "unknown"}", rankingMap)
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int
    ) {
        refreshFromService("Removed(${sbn?.packageName ?: "unknown"}, reason=$reason)", rankingMap)
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) {
        refreshFromService("RankingUpdate", rankingMap)
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        refreshFromService("InterruptionFilterChanged($interruptionFilter)")
    }

    override fun onListenerHintsChanged(hints: Int) {
        refreshFromService("ListenerHintsChanged($hints)")
    }

    override fun onNotificationChannelModified(
        pkg: String?,
        user: UserHandle?,
        channel: NotificationChannel?,
        modificationType: Int
    ) {
        refreshFromService("ChannelModified(${channel?.id ?: pkg}, type=$modificationType)")
    }

    override fun onNotificationChannelGroupModified(
        pkg: String?,
        user: UserHandle?,
        group: NotificationChannelGroup?,
        modificationType: Int
    ) {
        refreshFromService("ChannelGroupModified(${group?.id ?: pkg}, type=$modificationType)")
    }

    private fun refreshFromService(event: String, overrideRankingMap: RankingMap? = null) {
        val rankingMap = overrideRankingMap ?: runCatching { currentRanking }.getOrNull()
        val active = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val orderedKeys = rankingMap?.orderedKeys?.toList().orEmpty()
        val mapped = active.map { sbn ->
            val ranking = Ranking()
            val hasRanking = rankingMap?.getRanking(sbn.key, ranking) == true
            val sentimentLabel = if (hasRanking && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                when (ranking.userSentiment) {
                    Ranking.USER_SENTIMENT_POSITIVE -> "POSITIVE"
                    Ranking.USER_SENTIMENT_NEGATIVE -> "NEGATIVE"
                    else -> "NEUTRAL"
                }
            } else {
                "N/A"
            }
            ActiveNotificationRecord(
                key = sbn.key,
                packageName = sbn.packageName,
                id = sbn.id,
                tag = sbn.tag,
                postTimeMs = sbn.postTime,
                groupKey = sbn.groupKey,
                isOngoing = sbn.isOngoing,
                isClearable = sbn.isClearable,
                rank = if (hasRanking) ranking.rank else orderedKeys.indexOf(sbn.key),
                importance = if (hasRanking) ranking.importance else -1,
                importanceExplanation = if (hasRanking && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ranking.importanceExplanation?.toString().orEmpty()
                } else {
                    ""
                },
                canBubble = hasRanking && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ranking.canBubble(),
                isConversation = hasRanking && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ranking.isConversation,
                userSentimentLabel = sentimentLabel,
                smartActionsCount = if (hasRanking && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ranking.smartActions.size
                } else {
                    0
                },
                smartRepliesCount = if (hasRanking && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ranking.smartReplies.size
                } else {
                    0
                },
            )
        }
        _activeNotifications.value = mapped

        val snoozedCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { snoozedNotifications?.size ?: 0 }.getOrDefault(0)
        } else {
            0
        }
        _snoozedCount.value = snoozedCount

        val filter = runCatching { currentInterruptionFilter }.getOrDefault(INTERRUPTION_FILTER_ALL)
        val filterLabel = when (filter) {
            INTERRUPTION_FILTER_ALL -> "ALL"
            INTERRUPTION_FILTER_PRIORITY -> "PRIORITY"
            INTERRUPTION_FILTER_NONE -> "NONE"
            INTERRUPTION_FILTER_ALARMS -> "ALARMS"
            else -> "UNKNOWN($filter)"
        }
        val hints = runCatching { currentListenerHints }.getOrDefault(0)
        val nm = getSystemService(NotificationManager::class.java)
        val accessGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && nm != null) {
            nm.isNotificationListenerAccessGranted(ComponentName(this, AppNotificationListenerService::class.java))
        } else {
            true
        }
        _listenerStatus.value = NotificationListenerSnapshot(
            accessGranted = accessGranted,
            isConnected = true,
            interruptionFilterLabel = filterLabel,
            listenerHints = hints,
            lastEvent = event,
        )
    }

    companion object {
        @Volatile
        internal var activeInstance: AppNotificationListenerService? = null

        private val _listenerStatus = MutableStateFlow(
            NotificationListenerSnapshot(
                accessGranted = false,
                isConnected = false,
                interruptionFilterLabel = "UNKNOWN",
                listenerHints = 0,
                lastEvent = "Not bound yet"
            )
        )

        /** Live [StateFlow] of [NotificationListenerSnapshot]. */
        val listenerStatus: StateFlow<NotificationListenerSnapshot> = _listenerStatus.asStateFlow()

        private val _activeNotifications = MutableStateFlow<List<ActiveNotificationRecord>>(emptyList())

        /** Live [StateFlow] of active [ActiveNotificationRecord] items. */
        val activeNotifications: StateFlow<List<ActiveNotificationRecord>> = _activeNotifications.asStateFlow()

        private val _snoozedCount = MutableStateFlow(0)

        /** Live [StateFlow] of currently snoozed notification count. */
        val snoozedCount: StateFlow<Int> = _snoozedCount.asStateFlow()
    }
}

/**
 * UI-facing controller for checking notification listener access, requesting rebind,
 * and invoking cancel/snooze/filter actions on [AppNotificationListenerService].
 */
class NotificationListenerController(private val context: Context) {

    private val componentName = ComponentName(context, AppNotificationListenerService::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    /** Live status flow from [AppNotificationListenerService]. */
    val status: StateFlow<NotificationListenerSnapshot> = AppNotificationListenerService.listenerStatus

    /** Live active notifications flow from [AppNotificationListenerService]. */
    val activeNotifications: StateFlow<List<ActiveNotificationRecord>> =
        AppNotificationListenerService.activeNotifications

    /** Live snoozed notification count flow from [AppNotificationListenerService]. */
    val snoozedCount: StateFlow<Int> = AppNotificationListenerService.snoozedCount

    /**
     * Checks whether notification listener access is granted for [AppNotificationListenerService].
     */
    fun isAccessGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return false
        return notificationManager?.isNotificationListenerAccessGranted(componentName) == true
    }

    /**
     * Requests the platform to rebind [AppNotificationListenerService] via `requestRebind`.
     */
    fun requestRebind(): Result<Unit> = runCatching {
        NotificationListenerService.requestRebind(componentName)
    }

    /**
     * Cancels a notification by [key] if the listener service is currently connected.
     */
    fun cancelNotification(key: String): Boolean {
        val service = AppNotificationListenerService.activeInstance ?: return false
        return runCatching {
            service.cancelNotification(key)
            true
        }.getOrDefault(false)
    }

    /**
     * Snoozes a notification by [key] for [durationMs] if the listener service is connected (API 26+).
     */
    fun snoozeNotification(key: String, durationMs: Long = 60_000L): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val service = AppNotificationListenerService.activeInstance ?: return false
        return runCatching {
            service.snoozeNotification(key, durationMs)
            true
        }.getOrDefault(false)
    }

    /**
     * Requests an interruption filter change if the listener service is connected.
     */
    fun requestInterruptionFilter(filter: Int): Boolean {
        val service = AppNotificationListenerService.activeInstance ?: return false
        return runCatching {
            service.requestInterruptionFilter(filter)
            true
        }.getOrDefault(false)
    }

    /**
     * Cancels all clearable notifications via `NotificationListenerService.cancelAllNotifications()`.
     */
    fun cancelAllNotifications(): Boolean {
        val service = AppNotificationListenerService.activeInstance ?: return false
        return runCatching {
            service.cancelAllNotifications()
            true
        }.getOrDefault(false)
    }

    /**
     * Cancels notifications matching [keys] via `NotificationListenerService.cancelNotifications(String[])`.
     */
    fun cancelNotifications(keys: Array<String>): Boolean {
        if (keys.isEmpty()) return false
        val service = AppNotificationListenerService.activeInstance ?: return false
        return runCatching {
            service.cancelNotifications(keys)
            true
        }.getOrDefault(false)
    }

    /**
     * Clears requested listener hints via `NotificationListenerService.clearRequestedListenerHints()`.
     */
    fun clearRequestedListenerHints(): Boolean {
        val service = AppNotificationListenerService.activeInstance ?: return false
        return runCatching {
            service.clearRequestedListenerHints()
            true
        }.getOrDefault(false)
    }

    /**
     * Queries `NotificationListenerService.getNotificationChannels` for [packageName] (API 26+).
     */
    fun getNotificationChannels(packageName: String): Result<List<String>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Requires API 26+"))
        }
        val service = AppNotificationListenerService.activeInstance
            ?: return Result.failure(IllegalStateException("Listener not connected"))
        return getNotificationChannelsApi26(service, packageName)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getNotificationChannelsApi26(
        service: AppNotificationListenerService,
        packageName: String,
    ): Result<List<String>> = runCatching {
        val pkg = packageName.trim().ifEmpty { context.packageName }
        service.getNotificationChannels(pkg, Process.myUserHandle())
            .map { "${it.id} (${it.name}, imp=${it.importance})" }
    }

    /**
     * Queries `NotificationListenerService.getNotificationChannelGroups` for [packageName] (API 26+).
     */
    fun getNotificationChannelGroups(packageName: String): Result<List<String>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Requires API 26+"))
        }
        val service = AppNotificationListenerService.activeInstance
            ?: return Result.failure(IllegalStateException("Listener not connected"))
        return getNotificationChannelGroupsApi26(service, packageName)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getNotificationChannelGroupsApi26(
        service: AppNotificationListenerService,
        packageName: String,
    ): Result<List<String>> = runCatching {
        val pkg = packageName.trim().ifEmpty { context.packageName }
        service.getNotificationChannelGroups(pkg, Process.myUserHandle())
            .map { "${it.id} (${it.name}, channels=${it.channels.size})" }
    }

    /**
     * Creates a conversation notification channel for [packageName] via
     * `NotificationListenerService.createConversationNotificationChannelForPackage` (API 30+).
     */
    fun createConversationChannel(
        packageName: String,
        parentChannelId: String,
        conversationId: String,
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("Requires API 30+"))
        }
        val service = AppNotificationListenerService.activeInstance
            ?: return Result.failure(IllegalStateException("Listener not connected"))
        return createConversationChannelApi30(service, packageName, parentChannelId, conversationId)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun createConversationChannelApi30(
        service: AppNotificationListenerService,
        packageName: String,
        parentChannelId: String,
        conversationId: String,
    ): Result<String> = runCatching {
        val pkg = packageName.trim().ifEmpty { context.packageName }
        val channel = service.createConversationNotificationChannelForPackage(
            pkg,
            Process.myUserHandle(),
            parentChannelId.trim(),
            conversationId.trim(),
        )
        channel?.id ?: "null"
    }

    /**
     * Calls `NotificationListenerService.migrateNotificationFilter` (API 33+).
     */
    fun migrateNotificationFilter(
        defaultTypes: Int,
        disallowedPackages: List<String>,
    ): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("Requires API 33+"))
        }
        val service = AppNotificationListenerService.activeInstance
            ?: return Result.failure(IllegalStateException("Listener not connected"))
        return migrateNotificationFilterApi33(service, defaultTypes, disallowedPackages)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun migrateNotificationFilterApi33(
        service: AppNotificationListenerService,
        defaultTypes: Int,
        disallowedPackages: List<String>,
    ): Result<Unit> = runCatching {
        service.migrateNotificationFilter(defaultTypes, disallowedPackages)
    }
}
