package com.example.droidsample.ui.systempro

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.systempro.NotificationPostResult
import com.example.droidsample.systempro.RichNotificationEngine
import kotlin.math.roundToInt

private const val ID_MESSAGING = 4101
private const val ID_CALL = 4102
private const val ID_BIG_PICTURE = 4103
private const val ID_INBOX = 4104
private const val ID_PROGRESS_36 = 4105
private const val ID_BUBBLE = 4106

/**
 * Interactive tab for testing rich notification styles (`MessagingStyle`, `CallStyle`,
 * `BigPictureStyle`, `InboxStyle`, API 36 `ProgressStyle`, and `BubbleMetadata`).
 */
@Composable
internal fun RichNotificationsTab(
    engine: RichNotificationEngine,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(engine.hasPostPermission()) }
    var lastResult by remember { mutableStateOf<NotificationPostResult?>(null) }

    var conversationTitle by remember { mutableStateOf("System Pro Chat") }
    var messageBody by remember { mutableStateOf("Thermal & process telemetry looks nominal.") }
    var callerName by remember { mutableStateOf("Alex Rivera") }
    var bigPictureTitle by remember { mutableStateOf("System Snapshot") }
    var inboxTitle by remember { mutableStateOf("3 Diagnostics Updates") }
    var progressValue by remember { mutableFloatStateOf(65f) }
    var bubbleAutoExpand by remember { mutableStateOf(false) }
    var bubbleHeightDp by remember { mutableFloatStateOf(480f) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        hasPermission = engine.hasPostPermission()
    }

    val smallIcon = android.R.drawable.ic_dialog_info

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SystemProSectionCard(
                title = "Notification Permission & Channels",
                trailing = {
                    SystemProStatusChip(
                        text = if (hasPermission) "ALLOWED" else "DENIED",
                        containerColor = if (hasPermission) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        contentColor = if (hasPermission) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            ) {
                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Button(
                        onClick = {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Request POST_NOTIFICATIONS Permission")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            engine.ensureChannels()
                            hasPermission = engine.hasPostPermission()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ensure Channels")
                    }
                    OutlinedButton(
                        onClick = {
                            listOf(
                                ID_MESSAGING,
                                ID_CALL,
                                ID_BIG_PICTURE,
                                ID_INBOX,
                                ID_PROGRESS_36,
                                ID_BUBBLE
                            ).forEach { engine.cancel(it) }
                            lastResult = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel All")
                    }
                }
                NotificationResultBanner(result = lastResult)
            }
        }

        item {
            SystemProSectionCard(title = "MessagingStyle") {
                OutlinedTextField(
                    value = conversationTitle,
                    onValueChange = { conversationTitle = it },
                    label = { Text("Conversation Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = messageBody,
                    onValueChange = { messageBody = it },
                    label = { Text("Message Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val now = System.currentTimeMillis()
                        lastResult = engine.postMessagingNotification(
                            notificationId = ID_MESSAGING,
                            smallIconRes = smallIcon,
                            conversationTitle = conversationTitle.ifBlank { "System Pro Chat" },
                            senderName = "Bot",
                            messages = listOf(
                                messageBody.ifBlank { "Hello from System Pro" } to (now - 10_000L),
                                "Tap to inspect telemetry." to now
                            )
                        )
                        hasPermission = engine.hasPostPermission()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Post MessagingStyle")
                }
            }
        }

        item {
            SystemProSectionCard(title = "CallStyle (API 31+)") {
                OutlinedTextField(
                    value = callerName,
                    onValueChange = { callerName = it },
                    label = { Text("Caller Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        val declinePi = PendingIntent.getBroadcast(
                            context,
                            101,
                            Intent("com.example.droidsample.ACTION_DECLINE_CALL")
                                .setPackage(context.packageName),
                            flags
                        )
                        val answerPi = PendingIntent.getBroadcast(
                            context,
                            102,
                            Intent("com.example.droidsample.ACTION_ANSWER_CALL")
                                .setPackage(context.packageName),
                            flags
                        )
                        lastResult = engine.postIncomingCallNotification(
                            notificationId = ID_CALL,
                            smallIconRes = smallIcon,
                            callerName = callerName.ifBlank { "Incoming Caller" },
                            declineIntent = declinePi,
                            answerIntent = answerPi
                        )
                        hasPermission = engine.hasPostPermission()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Post Incoming CallStyle")
                }
            }
        }

        item {
            SystemProSectionCard(title = "BigPictureStyle & InboxStyle") {
                OutlinedTextField(
                    value = bigPictureTitle,
                    onValueChange = { bigPictureTitle = it },
                    label = { Text("BigPicture Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = inboxTitle,
                    onValueChange = { inboxTitle = it },
                    label = { Text("Inbox Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val bmp = createSampleBannerBitmap()
                            lastResult = engine.postBigPictureNotification(
                                notificationId = ID_BIG_PICTURE,
                                smallIconRes = smallIcon,
                                title = bigPictureTitle.ifBlank { "System Snapshot" },
                                summary = "Generated telemetry banner",
                                bitmap = bmp
                            )
                            hasPermission = engine.hasPostPermission()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("BigPicture")
                    }
                    Button(
                        onClick = {
                            lastResult = engine.postInboxNotification(
                                notificationId = ID_INBOX,
                                smallIconRes = smallIcon,
                                title = inboxTitle.ifBlank { "3 Diagnostics Updates" },
                                summaryText = "System Pro Summary",
                                lines = listOf(
                                    "ExitReasons: Queried successfully",
                                    "Thermal: Status nominal",
                                    "Alarms: Exact alarm ready"
                                )
                            )
                            hasPermission = engine.hasPostPermission()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("InboxStyle")
                    }
                }
            }
        }

        item {
            SystemProSectionCard(
                title = "API 36 Live Update ProgressStyle",
                trailing = {
                    SystemProStatusChip(
                        text = if (Build.VERSION.SDK_INT >= 36) "API 36+" else "API < 36",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            ) {
                val progressInt = progressValue.roundToInt().coerceIn(0, 100)
                Text(
                    text = "Progress: $progressInt / 100",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = progressValue,
                    onValueChange = { progressValue = it },
                    valueRange = 0f..100f
                )
                Button(
                    onClick = {
                        lastResult = engine.postLiveUpdateProgressNotification(
                            notificationId = ID_PROGRESS_36,
                            smallIconRes = smallIcon,
                            title = "System Sync Live Update",
                            subtitle = "Uploading diagnostics ($progressInt%)",
                            progress = progressInt,
                            maxProgress = 100
                        )
                        hasPermission = engine.hasPostPermission()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Post API 36 ProgressStyle")
                }
            }
        }

        item {
            SystemProSectionCard(title = "BubbleMetadata (API 30+)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-expand Bubble", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = bubbleAutoExpand,
                        onCheckedChange = { bubbleAutoExpand = it }
                    )
                }
                Text(
                    text = "Desired Height: ${bubbleHeightDp.roundToInt()} dp",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = bubbleHeightDp,
                    onValueChange = { bubbleHeightDp = it },
                    valueRange = 240f..640f
                )
                Button(
                    onClick = {
                        val launchIntent = context.packageManager
                            .getLaunchIntentForPackage(context.packageName)
                            ?: Intent().setClassName(
                                context.packageName,
                                "com.example.droidsample.MainActivity"
                            )
                        val bubbleFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        } else {
                            PendingIntent.FLAG_UPDATE_CURRENT
                        }
                        val bubblePi = PendingIntent.getActivity(
                            context,
                            103,
                            launchIntent,
                            bubbleFlags
                        )
                        lastResult = engine.postBubbleNotification(
                            notificationId = ID_BUBBLE,
                            smallIconRes = smallIcon,
                            title = "System Pro Bubble",
                            text = "Floating diagnostics bubble",
                            bubbleIntent = bubblePi,
                            desiredHeightDp = bubbleHeightDp.roundToInt(),
                            autoExpand = bubbleAutoExpand
                        )
                        hasPermission = engine.hasPostPermission()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Post Bubble Notification")
                }
            }
        }
    }
}

/** Banner displaying the outcome of a [NotificationPostResult] when non-null. */
@Composable
private fun NotificationResultBanner(result: NotificationPostResult?) {
    if (result == null) return
    val (text, isError) = when (result) {
        is NotificationPostResult.Posted ->
            "Posted ${result.styleName} (id=${result.notificationId})" to false
        NotificationPostResult.PermissionDenied ->
            "Permission denied: grant POST_NOTIFICATIONS or enable notifications in Settings." to true
        is NotificationPostResult.UnsupportedApi ->
            "${result.feature} requires Android API ${result.minApi}+." to true
        is NotificationPostResult.Failed ->
            "Failed: ${result.reason}" to true
    }
    Surface(
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(10.dp)
        )
    }
}

/** Generates a 640x320 gradient [Bitmap] used as a sample BigPicture notification banner. */
private fun createSampleBannerBitmap(): Bitmap {
    val width = 640
    val height = 320
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            Color.rgb(25, 118, 210),
            Color.rgb(0, 150, 136),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 40f
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("DroidSample System Pro", width / 2f, height / 2f + 14f, textPaint)
    return bitmap
}
