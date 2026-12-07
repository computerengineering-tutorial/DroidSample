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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.systempro.NotificationPostResult
import com.example.droidsample.systempro.RichNotificationEngine
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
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
    modifier: Modifier = Modifier,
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
        contract = ActivityResultContracts.RequestPermission(),
    ) { hasPermission = engine.hasPostPermission() }

    val smallIcon = android.R.drawable.ic_dialog_info

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Notification Permission & Channels",
                badge = {
                    LabStatusBadge(
                        text = if (hasPermission) "ALLOWED" else "DENIED",
                        tone = if (hasPermission) LabTone.SUCCESS else LabTone.ERROR,
                    )
                },
            ) {
                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    LabActionRow(
                        actions = listOf(
                            LabAction("Request POST_NOTIFICATIONS Permission", {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }),
                        ),
                    )
                }
                LabQuickActions(
                    "Ensure Channels" to {
                        engine.ensureChannels()
                        hasPermission = engine.hasPostPermission()
                    },
                    "Cancel All" to {
                        listOf(ID_MESSAGING, ID_CALL, ID_BIG_PICTURE, ID_INBOX, ID_PROGRESS_36, ID_BUBBLE)
                            .forEach { engine.cancel(it) }
                        lastResult = null
                    },
                    style = LabActionStyle.OUTLINED,
                )
                NotificationResultBanner(result = lastResult)
            }
        }

        item {
            LabSectionCard(title = "MessagingStyle") {
                LabTextField(conversationTitle, { conversationTitle = it }, "Conversation Title")
                LabTextField(messageBody, { messageBody = it }, "Message Text")
                LabActionRow(
                    actions = listOf(
                        LabAction("Post MessagingStyle", {
                            val now = System.currentTimeMillis()
                            lastResult = engine.postMessagingNotification(
                                notificationId = ID_MESSAGING,
                                smallIconRes = smallIcon,
                                conversationTitle = conversationTitle.ifBlank { "System Pro Chat" },
                                senderName = "Bot",
                                messages = listOf(
                                    messageBody.ifBlank { "Hello from System Pro" } to (now - 10_000L),
                                    "Tap to inspect telemetry." to now,
                                ),
                            )
                            hasPermission = engine.hasPostPermission()
                        }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "CallStyle (API 31+)") {
                LabTextField(callerName, { callerName = it }, "Caller Name")
                LabActionRow(
                    actions = listOf(
                        LabAction("Post Incoming CallStyle", {
                            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                            val declinePi = PendingIntent.getBroadcast(
                                context,
                                101,
                                Intent("com.example.droidsample.ACTION_DECLINE_CALL").setPackage(context.packageName),
                                flags,
                            )
                            val answerPi = PendingIntent.getBroadcast(
                                context,
                                102,
                                Intent("com.example.droidsample.ACTION_ANSWER_CALL").setPackage(context.packageName),
                                flags,
                            )
                            lastResult = engine.postIncomingCallNotification(
                                notificationId = ID_CALL,
                                smallIconRes = smallIcon,
                                callerName = callerName.ifBlank { "Incoming Caller" },
                                declineIntent = declinePi,
                                answerIntent = answerPi,
                            )
                            hasPermission = engine.hasPostPermission()
                        }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "BigPictureStyle & InboxStyle") {
                LabTextField(bigPictureTitle, { bigPictureTitle = it }, "BigPicture Title")
                LabTextField(inboxTitle, { inboxTitle = it }, "Inbox Title")
                LabQuickActions(
                    "BigPicture" to {
                        lastResult = engine.postBigPictureNotification(
                            notificationId = ID_BIG_PICTURE,
                            smallIconRes = smallIcon,
                            title = bigPictureTitle.ifBlank { "System Snapshot" },
                            summary = "Generated telemetry banner",
                            bitmap = createSampleBannerBitmap(),
                        )
                        hasPermission = engine.hasPostPermission()
                    },
                    "InboxStyle" to {
                        lastResult = engine.postInboxNotification(
                            notificationId = ID_INBOX,
                            smallIconRes = smallIcon,
                            title = inboxTitle.ifBlank { "3 Diagnostics Updates" },
                            summaryText = "System Pro Summary",
                            lines = listOf(
                                "ExitReasons: Queried successfully",
                                "Thermal: Status nominal",
                                "Alarms: Exact alarm ready",
                            ),
                        )
                        hasPermission = engine.hasPostPermission()
                    },
                    style = LabActionStyle.FILLED,
                )
            }
        }

        item {
            val progressInt = progressValue.roundToInt().coerceIn(0, 100)
            LabSectionCard(
                title = "API 36 Live Update ProgressStyle",
                badge = {
                    LabStatusBadge(
                        text = if (Build.VERSION.SDK_INT >= 36) "API 36+" else "API < 36",
                        tone = LabTone.INFO,
                    )
                },
            ) {
                LabLabeledSlider(
                    label = "Progress",
                    value = progressValue,
                    onValueChange = { progressValue = it },
                    valueText = "$progressInt / 100",
                    valueRange = 0f..100f,
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Post API 36 ProgressStyle", {
                            lastResult = engine.postLiveUpdateProgressNotification(
                                notificationId = ID_PROGRESS_36,
                                smallIconRes = smallIcon,
                                title = "System Sync Live Update",
                                subtitle = "Uploading diagnostics ($progressInt%)",
                                progress = progressInt,
                                maxProgress = 100,
                            )
                            hasPermission = engine.hasPostPermission()
                        }),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "BubbleMetadata (API 30+)") {
                LabSwitchRow("Auto-expand Bubble", bubbleAutoExpand, { bubbleAutoExpand = it })
                LabLabeledSlider(
                    label = "Desired Height",
                    value = bubbleHeightDp,
                    onValueChange = { bubbleHeightDp = it },
                    valueText = "${bubbleHeightDp.roundToInt()} dp",
                    valueRange = 240f..640f,
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Post Bubble Notification", {
                            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                                ?: Intent().setClassName(context.packageName, "com.example.droidsample.MainActivity")
                            val bubbleFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                            } else {
                                PendingIntent.FLAG_UPDATE_CURRENT
                            }
                            val bubblePi = PendingIntent.getActivity(context, 103, launchIntent, bubbleFlags)
                            lastResult = engine.postBubbleNotification(
                                notificationId = ID_BUBBLE,
                                smallIconRes = smallIcon,
                                title = "System Pro Bubble",
                                text = "Floating diagnostics bubble",
                                bubbleIntent = bubblePi,
                                desiredHeightDp = bubbleHeightDp.roundToInt(),
                                autoExpand = bubbleAutoExpand,
                            )
                            hasPermission = engine.hasPostPermission()
                        }),
                    ),
                )
            }
        }

        item {
            var personSummary by remember { mutableStateOf<String?>(null) }
            var zenSummary by remember { mutableStateOf<String?>(null) }
            var personIsBot by remember { mutableStateOf(false) }
            LabCollapsibleSection(
                title = "Platform Person & ZenPolicy Builders",
                subtitle = "android.app.Person.Builder (API 28+), Condition & ZenPolicy/ZenDeviceEffects",
                initialExpanded = false,
            ) {
                LabSwitchRow(
                    title = "Mark Person as Bot",
                    checked = personIsBot,
                    onCheckedChange = { personIsBot = it },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Build Person (API 28+)", {
                            val senderName = "DroidSample"
                            personSummary = engine.buildRichPlatformPerson(
                                name = senderName,
                                uri = "mailto:sender@example.com",
                                key = "key_$senderName",
                                isBot = personIsBot,
                                isImportant = true,
                                iconRes = smallIcon,
                            )
                        }),
                        LabAction("Build ZenPolicy & Effects", {
                            zenSummary = engine.buildZenPolicyAndEffectsSummary()
                        }, style = LabActionStyle.TONAL),
                    ),
                )
                personSummary?.let { LabCodeBlock(text = it, title = "android.app.Person") }
                zenSummary?.let { LabCodeBlock(text = it, title = "Condition / ZenPolicy / ZenDeviceEffects") }
            }
        }
    }
}

/**
 * Banner displaying the outcome of a [NotificationPostResult] when non-null.
 */
@Composable
private fun NotificationResultBanner(result: NotificationPostResult?) {
    if (result == null) return
    val (text, isError) = when (result) {
        is NotificationPostResult.Posted -> "Posted ${result.styleName} (id=${result.notificationId})" to false
        NotificationPostResult.PermissionDenied -> "Permission denied: grant POST_NOTIFICATIONS or enable notifications in Settings." to true
        is NotificationPostResult.UnsupportedApi -> "${result.feature} requires Android API ${result.minApi}+." to true
        is NotificationPostResult.Failed -> "Failed: ${result.reason}" to true
    }
    LabBanner(message = text, tone = if (isError) LabTone.ERROR else LabTone.SUCCESS)
}

/**
 * Generates a 640x320 gradient [Bitmap] used as a sample BigPicture notification banner.
 */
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
            Shader.TileMode.CLAMP,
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
