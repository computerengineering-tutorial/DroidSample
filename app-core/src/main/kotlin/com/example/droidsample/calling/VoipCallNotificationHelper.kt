package com.example.droidsample.calling

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.droidsample.R

/**
 * Builds and manages call-style notifications for self-managed VoIP calls.
 *
 * Uses [Notification.CallStyle] on Android 12 (API 31+) for system-native Answer/Decline/Hang-up
 * UI in the status bar and lock screen, with a clean [NotificationCompat.Builder] fallback on
 * older API levels.
 */
object VoipCallNotificationHelper {

    const val CHANNEL_ID = "droidsample_voip_calls"
    const val NOTIFICATION_ID = 4401

    private const val ACTION_ANSWER = "com.example.droidsample.calling.ACTION_ANSWER_VOIP"
    private const val ACTION_DECLINE = "com.example.droidsample.calling.ACTION_DECLINE_VOIP"
    private const val ACTION_HANGUP = "com.example.droidsample.calling.ACTION_HANGUP_VOIP"

    /**
     * Ensures the high-importance VoIP call notification channel exists (API 26+).
     */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "VoIP Calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Incoming and ongoing self-managed VoIP call alerts"
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Builds an incoming or ongoing call [Notification] for [callerName] / [callerNumber].
     *
     * @param isIncoming True renders Answer + Decline actions; false renders an ongoing Hang Up action.
     */
    fun buildCallNotification(
        context: Context,
        callerName: String,
        callerNumber: String,
        isIncoming: Boolean,
        contentIntent: PendingIntent? = null,
    ): Notification {
        ensureChannel(context)
        val displayTitle = callerName.ifBlank { callerNumber.ifBlank { "VoIP Call" } }

        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val launchIntent = contentIntent ?: PendingIntent.getActivity(
            context,
            100,
            Intent(context, InCallActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            piFlags,
        )
        val answerIntent = PendingIntent.getBroadcast(context, 101, Intent(ACTION_ANSWER).setPackage(context.packageName), piFlags)
        val declineIntent = PendingIntent.getBroadcast(context, 102, Intent(ACTION_DECLINE).setPackage(context.packageName), piFlags)
        val hangupIntent = PendingIntent.getBroadcast(context, 103, Intent(ACTION_HANGUP).setPackage(context.packageName), piFlags)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val caller = Person.Builder()
                .setName(displayTitle)
                .setImportant(true)
                .build()
            val callStyle = if (isIncoming) {
                Notification.CallStyle.forIncomingCall(caller, declineIntent, answerIntent)
            } else {
                Notification.CallStyle.forOngoingCall(caller, hangupIntent)
            }
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(displayTitle)
                .setContentText(if (isIncoming) "Incoming VoIP call • $callerNumber" else "Ongoing VoIP call • $callerNumber")
                .setContentIntent(launchIntent)
                .setFullScreenIntent(launchIntent, isIncoming)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setStyle(callStyle)
                .build()
        } else {
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(displayTitle)
                .setContentText(if (isIncoming) "Incoming VoIP call • $callerNumber" else "Ongoing VoIP call • $callerNumber")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setContentIntent(launchIntent)
                .setFullScreenIntent(launchIntent, isIncoming)
                .setOngoing(true)

            if (isIncoming) {
                builder
                    .addAction(android.R.drawable.ic_menu_call, "Answer", answerIntent)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Decline", declineIntent)
            } else {
                builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hang Up", hangupIntent)
            }
            builder.build()
        }
    }

    /**
     * Dismisses the active VoIP call notification if present.
     */
    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(NOTIFICATION_ID)
    }
}
