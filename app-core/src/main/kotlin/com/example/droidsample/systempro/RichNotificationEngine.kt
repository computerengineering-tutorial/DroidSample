package com.example.droidsample.systempro

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.app.Person as CompatPerson

/**
 * Engine for creating notification channel groups/channels and posting rich notifications
 * including MessagingStyle, CallStyle (API 31+), BigPictureStyle, InboxStyle,
 * Notification.ProgressStyle (API 36+), and BubbleMetadata (API 30+).
 */
class RichNotificationEngine(private val context: Context) {

    private val notificationManagerCompat: NotificationManagerCompat =
        NotificationManagerCompat.from(context)

    private val systemNotificationManager: NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    /**
     * Checks whether notification posting is permitted (including `POST_NOTIFICATIONS` on API 33+).
     */
    fun hasPostPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return notificationManagerCompat.areNotificationsEnabled()
    }

    /**
     * Creates a `NotificationChannelGroup` and standard/high-priority `NotificationChannel`s on API 26+.
     */
    fun ensureChannels(
        groupId: String = DEFAULT_GROUP_ID,
        groupName: CharSequence = DEFAULT_GROUP_NAME,
        channelId: String = DEFAULT_CHANNEL_ID,
        channelName: CharSequence = DEFAULT_CHANNEL_NAME,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = systemNotificationManager ?: return
        createChannelGroupAndChannelApi26(nm, groupId, groupName, channelId, channelName, importance)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createChannelGroupAndChannelApi26(
        nm: NotificationManager,
        groupId: String,
        groupName: CharSequence,
        channelId: String,
        channelName: CharSequence,
        importance: Int
    ) {
        nm.createNotificationChannelGroup(NotificationChannelGroup(groupId, groupName))
        val channel = NotificationChannel(channelId, channelName, importance).apply {
            group = groupId
            description = "System Pro rich notifications"
        }
        nm.createNotificationChannel(channel)
    }

    /**
     * Posts a `MessagingStyle` notification.
     */
    fun postMessagingNotification(
        notificationId: Int,
        @DrawableRes smallIconRes: Int,
        conversationTitle: String,
        senderName: String,
        messages: List<Pair<String, Long>>,
        channelId: String = DEFAULT_CHANNEL_ID
    ): NotificationPostResult {
        ensureChannels(channelId = channelId)
        val user = CompatPerson.Builder().setName("Me").build()
        val sender = CompatPerson.Builder().setName(senderName).build()
        val style = NotificationCompat.MessagingStyle(user)
            .setConversationTitle(conversationTitle)
        messages.forEach { (text, timestamp) ->
            style.addMessage(text, timestamp, sender)
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIconRes)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        return notifySafely(notificationId, "MessagingStyle", notification)
    }

    /**
     * Posts a `Notification.CallStyle` incoming-call notification on API 31+.
     */
    fun postIncomingCallNotification(
        notificationId: Int,
        @DrawableRes smallIconRes: Int,
        callerName: String,
        declineIntent: PendingIntent,
        answerIntent: PendingIntent,
        channelId: String = CALL_CHANNEL_ID
    ): NotificationPostResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return NotificationPostResult.UnsupportedApi(
                minApi = Build.VERSION_CODES.S,
                feature = "Notification.CallStyle"
            )
        }
        ensureChannels(
            channelId = channelId,
            channelName = "Incoming Calls",
            importance = NotificationManager.IMPORTANCE_HIGH
        )
        val notification = buildCallStyleApi31(
            smallIconRes = smallIconRes,
            callerName = callerName,
            declineIntent = declineIntent,
            answerIntent = answerIntent,
            channelId = channelId
        )
        return notifySafely(notificationId, "CallStyle", notification)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildCallStyleApi31(
        @DrawableRes smallIconRes: Int,
        callerName: String,
        declineIntent: PendingIntent,
        answerIntent: PendingIntent,
        channelId: String
    ): Notification {
        val caller = android.app.Person.Builder()
            .setName(callerName)
            .setImportant(true)
            .build()
        val callStyle = Notification.CallStyle.forIncomingCall(caller, declineIntent, answerIntent)
        return Notification.Builder(context, channelId)
            .setSmallIcon(smallIconRes)
            .setContentTitle(callerName)
            .setCategory(Notification.CATEGORY_CALL)
            .setStyle(callStyle)
            .setOngoing(true)
            .build()
    }

    /**
     * Posts a `BigPictureStyle` notification.
     */
    fun postBigPictureNotification(
        notificationId: Int,
        @DrawableRes smallIconRes: Int,
        title: String,
        summary: String,
        bitmap: Bitmap,
        channelId: String = DEFAULT_CHANNEL_ID
    ): NotificationPostResult {
        ensureChannels(channelId = channelId)
        val style = NotificationCompat.BigPictureStyle()
            .bigPicture(bitmap)
            .setBigContentTitle(title)
            .setSummaryText(summary)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIconRes)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(style)
            .setAutoCancel(true)
            .build()

        return notifySafely(notificationId, "BigPictureStyle", notification)
    }

    /**
     * Posts an `InboxStyle` notification with multiple summary lines.
     */
    fun postInboxNotification(
        notificationId: Int,
        @DrawableRes smallIconRes: Int,
        title: String,
        summaryText: String,
        lines: List<String>,
        channelId: String = DEFAULT_CHANNEL_ID
    ): NotificationPostResult {
        ensureChannels(channelId = channelId)
        val style = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
            .setSummaryText(summaryText)
        lines.forEach { line -> style.addLine(line) }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIconRes)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setStyle(style)
            .setAutoCancel(true)
            .build()

        return notifySafely(notificationId, "InboxStyle", notification)
    }

    /**
     * Posts an API 36+ Live Update notification using `Notification.ProgressStyle`.
     */
    fun postLiveUpdateProgressNotification(
        notificationId: Int,
        @DrawableRes smallIconRes: Int,
        title: String,
        subtitle: String,
        progress: Int,
        maxProgress: Int = 100,
        channelId: String = DEFAULT_CHANNEL_ID
    ): NotificationPostResult {
        if (Build.VERSION.SDK_INT < 36) {
            return NotificationPostResult.UnsupportedApi(
                minApi = 36,
                feature = "Notification.ProgressStyle"
            )
        }
        ensureChannels(channelId = channelId)
        val notification = buildProgressStyleApi36(
            smallIconRes = smallIconRes,
            title = title,
            subtitle = subtitle,
            progress = progress.coerceIn(0, maxProgress.coerceAtLeast(1)),
            channelId = channelId
        )
        return notifySafely(notificationId, "ProgressStyle", notification)
    }

    @RequiresApi(36)
    private fun buildProgressStyleApi36(
        @DrawableRes smallIconRes: Int,
        title: String,
        subtitle: String,
        progress: Int,
        channelId: String
    ): Notification {
        val progressStyle = Notification.ProgressStyle()
            .setProgress(progress)
            .setStyledByProgress(true)

        return Notification.Builder(context, channelId)
            .setSmallIcon(smallIconRes)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(progressStyle)
            .setOnlyAlertOnce(true)
            .build()
    }

    /**
     * Posts a notification with `Notification.BubbleMetadata` on API 30+.
     */
    fun postBubbleNotification(
        notificationId: Int,
        @DrawableRes smallIconRes: Int,
        title: String,
        text: String,
        bubbleIntent: PendingIntent,
        desiredHeightDp: Int = 480,
        autoExpand: Boolean = false,
        channelId: String = DEFAULT_CHANNEL_ID
    ): NotificationPostResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return NotificationPostResult.UnsupportedApi(
                minApi = Build.VERSION_CODES.R,
                feature = "BubbleMetadata"
            )
        }
        ensureChannels(
            channelId = channelId,
            importance = NotificationManager.IMPORTANCE_HIGH
        )
        val notification = buildBubbleNotificationApi30(
            smallIconRes = smallIconRes,
            title = title,
            text = text,
            bubbleIntent = bubbleIntent,
            desiredHeightDp = desiredHeightDp,
            autoExpand = autoExpand,
            channelId = channelId
        )
        return notifySafely(notificationId, "BubbleMetadata", notification)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildBubbleNotificationApi30(
        @DrawableRes smallIconRes: Int,
        title: String,
        text: String,
        bubbleIntent: PendingIntent,
        desiredHeightDp: Int,
        autoExpand: Boolean,
        channelId: String
    ): Notification {
        val icon = Icon.createWithResource(context, smallIconRes)
        val bubbleMetadata = Notification.BubbleMetadata.Builder(bubbleIntent, icon)
            .setDesiredHeight(desiredHeightDp)
            .setAutoExpandBubble(autoExpand)
            .setSuppressNotification(false)
            .build()

        return Notification.Builder(context, channelId)
            .setSmallIcon(smallIconRes)
            .setContentTitle(title)
            .setContentText(text)
            .setBubbleMetadata(bubbleMetadata)
            .setAutoCancel(true)
            .build()
    }

    /**
     * Builds a platform `android.app.Person` (API 28+) exercising `setName`, `setIcon`,
     * `setUri`, `setKey`, `setBot`, and `setImportant`, and returns a diagnostic summary.
     */
    fun buildRichPlatformPerson(
        name: String,
        uri: String?,
        key: String?,
        isBot: Boolean,
        isImportant: Boolean,
        @DrawableRes iconRes: Int? = null,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "android.app.Person requires API 28+"
        }
        return buildRichPlatformPersonApi28(name, uri, key, isBot, isImportant, iconRes)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildRichPlatformPersonApi28(
        name: String,
        uri: String?,
        key: String?,
        isBot: Boolean,
        isImportant: Boolean,
        @DrawableRes iconRes: Int?,
    ): String {
        val builder = android.app.Person.Builder()
            .setName(name.ifBlank { "DroidSample User" })
            .setUri(uri?.takeIf { it.isNotBlank() } ?: "mailto:user@example.com")
            .setKey(key?.takeIf { it.isNotBlank() } ?: "droidsample_person_1")
            .setBot(isBot)
            .setImportant(isImportant)
        if (iconRes != null) {
            builder.setIcon(Icon.createWithResource(context, iconRes))
        }
        val person = builder.build()
        return "Person(name=${person.name}, key=${person.key}, uri=${person.uri}, bot=${person.isBot}, important=${person.isImportant})"
    }

    /**
     * Builds a `Condition`, `ZenPolicy` (API 29+), and `ZenDeviceEffects` (API 35+) preview string.
     */
    fun buildZenPolicyAndEffectsSummary(
        allowAlarms: Boolean = true,
        allowMedia: Boolean = false,
        dimWallpaper: Boolean = true,
        useNightMode: Boolean = true,
    ): String {
        val condUri = android.service.notification.Condition.newId(context)
            .appendPath("droidsample_rule")
            .build()
        val condition = android.service.notification.Condition(
            condUri,
            "DroidSample Focus Rule",
            android.service.notification.Condition.STATE_TRUE,
        )
        val zenPolicyDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val policy = android.service.notification.ZenPolicy.Builder()
                .allowAlarms(allowAlarms)
                .allowMedia(allowMedia)
                .allowCalls(android.service.notification.ZenPolicy.PEOPLE_TYPE_CONTACTS)
                .allowMessages(android.service.notification.ZenPolicy.PEOPLE_TYPE_STARRED)
                .showBadges(false)
                .showLights(false)
                .build()
            "ZenPolicy(alarms=${policy.priorityCategoryAlarms}, media=${policy.priorityCategoryMedia})"
        } else {
            "ZenPolicy(API 29+)"
        }
        val effectsDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val effects = android.service.notification.ZenDeviceEffects.Builder()
                .setShouldDimWallpaper(dimWallpaper)
                .setShouldUseNightMode(useNightMode)
                .setShouldDisplayGrayscale(false)
                .setShouldSuppressAmbientDisplay(true)
                .build()
            "ZenDeviceEffects(dim=${effects.shouldDimWallpaper()}, night=${effects.shouldUseNightMode()})"
        } else {
            "ZenDeviceEffects(API 35+)"
        }
        return "Condition(${android.service.notification.Condition.stateToString(condition.state)}) | $zenPolicyDesc | $effectsDesc"
    }

    /**
     * Cancels a posted notification by ID.
     */
    fun cancel(notificationId: Int) {
        notificationManagerCompat.cancel(notificationId)
    }

    @SuppressLint("MissingPermission")
    private fun notifySafely(
        notificationId: Int,
        styleName: String,
        notification: Notification
    ): NotificationPostResult {
        if (!hasPostPermission()) {
            return NotificationPostResult.PermissionDenied
        }
        return runCatching {
            notificationManagerCompat.notify(notificationId, notification)
            NotificationPostResult.Posted(notificationId, styleName)
        }.getOrElse { error ->
            NotificationPostResult.Failed(error.message ?: "Failed to post notification")
        }
    }

    companion object {
        const val DEFAULT_GROUP_ID = "system_pro_group"
        const val DEFAULT_GROUP_NAME = "System Pro"
        const val DEFAULT_CHANNEL_ID = "system_pro_rich_channel"
        const val DEFAULT_CHANNEL_NAME = "System Pro Notifications"
        const val CALL_CHANNEL_ID = "system_pro_call_channel"
    }
}
