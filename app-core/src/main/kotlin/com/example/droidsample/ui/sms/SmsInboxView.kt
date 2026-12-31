package com.example.droidsample.ui.sms

import android.Manifest
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.droidsample.sms.SmsConversation
import com.example.droidsample.sms.SmsDatabaseRepository
import com.example.droidsample.sms.SmsMessageItem
import com.example.droidsample.sms.SmsSenderHelper
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabEmptyState
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Composable view for browsing SMS conversation threads, viewing and replying within a thread,
 * toggling read status, and deleting messages or threads, with mock-data fallback when needed.
 */
@Composable
fun SmsInboxView(
    repository: SmsDatabaseRepository,
    senderHelper: SmsSenderHelper,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var useMockData by remember { mutableStateOf(false) }
    var showAllMessagesMode by remember { mutableStateOf(false) }
    var conversations by remember { mutableStateOf<List<SmsConversation>>(emptyList()) }
    var allMessages by remember { mutableStateOf<List<SmsMessageItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var selectedThread by remember { mutableStateOf<SmsConversation?>(null) }
    var threadMessages by remember { mutableStateOf<List<SmsMessageItem>>(emptyList()) }
    var replyText by remember { mutableStateOf("") }
    var messageToDelete by remember { mutableStateOf<SmsMessageItem?>(null) }
    var threadToDelete by remember { mutableStateOf<SmsConversation?>(null) }

    val permissionState = rememberLabPermissionState(listOf(Manifest.permission.READ_SMS))
    val hasReadPermission = permissionState.allGranted || repository.hasReadSmsPermission()

    val refreshConversations: () -> Unit = {
        scope.launch {
            if (useMockData) {
                conversations = repository.getMockConversations()
                allMessages = conversations.flatMap { repository.getMockMessagesForThread(it.threadId) }
                errorMessage = null
            } else if (!hasReadPermission) {
                conversations = emptyList()
                allMessages = emptyList()
                errorMessage = "READ_SMS permission is required to read real messages. Enable Mock Mode to preview sample threads."
            } else {
                loadConversations(repository, false) { list, err ->
                    conversations = list
                    errorMessage = err
                }
                allMessages = repository.getAllMessages(limit = 100).getOrDefault(emptyList())
            }
        }
    }

    val refreshThread: (Long) -> Unit = { threadId ->
        scope.launch {
            threadMessages = if (useMockData) {
                repository.getMockMessagesForThread(threadId)
            } else if (!hasReadPermission) {
                emptyList()
            } else {
                repository.getMessagesForThread(threadId).getOrDefault(emptyList())
            }
            refreshConversations()
        }
    }

    LaunchedEffect(hasReadPermission, useMockData) {
        isLoading = true
        if (useMockData) {
            conversations = repository.getMockConversations()
            allMessages = conversations.flatMap { repository.getMockMessagesForThread(it.threadId) }
            errorMessage = null
            isLoading = false
        } else if (!hasReadPermission) {
            conversations = emptyList()
            allMessages = emptyList()
            errorMessage = "READ_SMS permission is required to read real messages. Enable Mock Mode to preview sample threads."
            isLoading = false
        } else {
            errorMessage = null
            repository.observeConversations(limit = 50).collect { list ->
                conversations = list
                allMessages = repository.getAllMessages(limit = 100).getOrDefault(emptyList())
                isLoading = false
            }
        }
    }

    LaunchedEffect(selectedThread?.threadId, hasReadPermission, useMockData) {
        val activeThread = selectedThread ?: return@LaunchedEffect
        if (useMockData) {
            threadMessages = repository.getMockMessagesForThread(activeThread.threadId)
        } else if (hasReadPermission) {
            repository.observeThread(activeThread.threadId).collect { msgs ->
                threadMessages = msgs
            }
        } else {
            threadMessages = emptyList()
        }
    }

    val filteredConversations = remember(conversations, searchQuery) {
        if (searchQuery.isBlank()) conversations
        else conversations.filter { it.address.contains(searchQuery, true) || it.snippet.contains(searchQuery, true) }
    }
    val filteredMessages = remember(allMessages, searchQuery) {
        if (searchQuery.isBlank()) allMessages
        else allMessages.filter { it.address.contains(searchQuery, true) || it.body.contains(searchQuery, true) }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(DroidSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
    ) {
        LabTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = "Search Threads",
            placeholder = "Search address or message...",
            trailingIcon = if (searchQuery.isNotEmpty()) {
                { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Close, "Clear") } }
            } else null,
        )

        LabSectionCard(
            title = "Inbox Controls",
            icon = Icons.Default.Forum,
            badge = {
                LabStatusBadge(
                    text = when {
                        useMockData -> "Mock Simulator"
                        !hasReadPermission -> "Permission Needed"
                        else -> "Telephony Provider"
                    },
                    tone = when {
                        useMockData -> LabTone.WARNING
                        !hasReadPermission -> LabTone.ERROR
                        else -> LabTone.SUCCESS
                    },
                )
            },
            headerAction = {
                IconButton(onClick = refreshConversations) { Icon(Icons.Default.Refresh, "Refresh") }
            },
        ) {
            LabChipSelector(
                options = listOf(false, true),
                selected = showAllMessagesMode,
                onSelect = { showAllMessagesMode = it },
                labelProvider = { if (it) "All Messages" else "Threads" },
            )
            LabSwitchRow(
                title = "Mock Simulator Mode",
                subtitle = "Preview sample conversations without reading the device SMS database",
                checked = useMockData,
                onCheckedChange = { useMockData = it },
            )
        }

        errorMessage?.let { LabBanner(it, tone = LabTone.WARNING) }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                showAllMessagesMode && filteredMessages.isEmpty() ->
                    LabEmptyState(Icons.Default.Forum, "No Messages Found", "Try clearing your search filter or enabling Mock Mode.")
                showAllMessagesMode -> LazyColumn(verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    items(filteredMessages) { msg ->
                        LabSectionCard(
                            title = msg.address,
                            subtitle = "${msg.typeLabel} (status=${msg.status}) · ${LabFormatters.formatTimestamp(msg.date, withDate = true)}",
                            badge = { LabStatusBadge(msg.typeLabel, if (msg.type == 2) LabTone.INFO else LabTone.PRIMARY) },
                        ) {
                            Text(msg.body, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                filteredConversations.isEmpty() ->
                    LabEmptyState(Icons.Default.Forum, "No Conversation Threads", "No SMS threads match your current filter.")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    items(filteredConversations) { conv ->
                        ConversationItemCard(
                            conversation = conv,
                            onClick = {
                                selectedThread = conv
                                refreshThread(conv.threadId)
                            },
                            onMarkReadToggle = {
                                scope.launch {
                                    val markRead = conv.unreadCount > 0
                                    repository.markThreadRead(conv.threadId, markRead).onSuccess {
                                        Toast.makeText(context, if (markRead) "Marked as read" else "Marked as unread", Toast.LENGTH_SHORT).show()
                                        refreshConversations()
                                    }.onFailure {
                                        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onDeleteClick = { threadToDelete = conv },
                        )
                    }
                }
            }
        }
    }

    selectedThread?.let { thread ->
        val hasUnread = threadMessages.any { !it.read }
        val toggleThreadRead = {
            scope.launch {
                repository.markThreadRead(thread.threadId, hasUnread).onSuccess {
                    Toast.makeText(context, if (hasUnread) "Thread marked read" else "Thread marked unread", Toast.LENGTH_SHORT).show()
                    refreshThread(thread.threadId)
                }.onFailure {
                    Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
            Unit
        }
        AlertDialog(
            onDismissRequest = { selectedThread = null },
            modifier = Modifier.fillMaxWidth(0.95f),
            title = {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(thread.address, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Thread #${thread.threadId} · ${threadMessages.size} messages", style = MaterialTheme.typography.labelSmall)
                    }
                    Row {
                        IconButton(onClick = toggleThreadRead) {
                            Icon(if (hasUnread) Icons.Default.MarkEmailRead else Icons.Default.MarkEmailUnread, "Toggle Read Status")
                        }
                        IconButton(onClick = { threadToDelete = thread }) {
                            Icon(Icons.Default.Delete, "Delete Thread", tint = MaterialTheme.colorScheme.error)
                        }
                        IconButton(onClick = { selectedThread = null }) { Icon(Icons.Default.Close, "Close") }
                    }
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth().height(400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(threadMessages) { msg ->
                            val isSent = msg.type == 2
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (isSent) Arrangement.End else Arrangement.Start) {
                                Surface(
                                    color = if (isSent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(DroidSpacing.tileCorner),
                                    modifier = Modifier.widthIn(max = 290.dp),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(msg.body, style = MaterialTheme.typography.bodyMedium)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                text = if (!msg.read && !isSent) "${msg.typeLabel} · Unread" else msg.typeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (!msg.read && !isSent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            )
                                            Text(LabFormatters.formatTimestamp(msg.date, withDate = true), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        repository.markAsRead(msg.id, !msg.read).onSuccess { refreshThread(thread.threadId) }
                                                            .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
                                                    }
                                                },
                                                modifier = Modifier.size(24.dp),
                                            ) {
                                                Icon(if (msg.read) Icons.Default.MarkEmailUnread else Icons.Default.MarkEmailRead, "Toggle Read", modifier = Modifier.size(16.dp))
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            IconButton(onClick = { messageToDelete = msg }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Default.Delete, "Delete Message", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        LabTextField(replyText, { replyText = it }, "Quick reply", placeholder = "Type a reply...", modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    val textToSend = replyText.trim()
                                    if (useMockData) {
                                        Toast.makeText(context, "Mock mode: reply not sent over cellular network", Toast.LENGTH_SHORT).show()
                                        replyText = ""
                                    } else {
                                        senderHelper.sendSms(thread.address, textToSend)
                                            .onSuccess {
                                                replyText = ""
                                                scope.launch {
                                                    repository.insertSentMessage(thread.address, textToSend)
                                                    delay(800)
                                                    refreshThread(thread.threadId)
                                                }
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(context, "Reply failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                            }
                                    }
                                }
                            },
                        ) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = toggleThreadRead) { Text(if (hasUnread) "Mark All Read" else "Mark All Unread") } },
            dismissButton = { TextButton(onClick = { selectedThread = null }) { Text("Done") } },
        )
    }

    messageToDelete?.let { msg ->
        ConfirmDeleteDialog(
            title = "Delete Message",
            message = "Are you sure you want to delete this SMS from the device database? This action cannot be undone.",
            onDismiss = { messageToDelete = null },
            onConfirm = {
                scope.launch {
                    repository.deleteMessage(msg.id).onSuccess {
                        Toast.makeText(context, "Message deleted", Toast.LENGTH_SHORT).show()
                        selectedThread?.let { refreshThread(it.threadId) }
                    }.onFailure { Toast.makeText(context, "Delete failed: ${it.message}", Toast.LENGTH_SHORT).show() }
                    messageToDelete = null
                }
            },
        )
    }

    threadToDelete?.let { thread ->
        ConfirmDeleteDialog(
            title = "Delete Entire Conversation",
            message = "Are you sure you want to delete all messages with ${thread.address}? This action cannot be undone.",
            onDismiss = { threadToDelete = null },
            onConfirm = {
                scope.launch {
                    repository.deleteThread(thread.threadId).onSuccess {
                        Toast.makeText(context, "Conversation deleted", Toast.LENGTH_SHORT).show()
                        if (selectedThread?.threadId == thread.threadId) selectedThread = null
                        refreshConversations()
                    }.onFailure { Toast.makeText(context, "Delete failed: ${it.message}", Toast.LENGTH_SHORT).show() }
                    threadToDelete = null
                }
            },
        )
    }
}

/** Confirmation dialog for destructive SMS message or conversation deletion. */
@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Loads SMS conversations from [repository], falling back to mock conversations when [forceMock]
 * is true, the repository returns an empty list, or loading fails.
 */
private suspend fun loadConversations(
    repository: SmsDatabaseRepository,
    forceMock: Boolean,
    onResult: (List<SmsConversation>, String?) -> Unit,
) {
    if (forceMock) {
        onResult(repository.getMockConversations(), null)
        return
    }
    val res = repository.getConversations()
    if (res.isSuccess) {
        onResult(res.getOrDefault(emptyList()), null)
    } else {
        onResult(emptyList(), res.exceptionOrNull()?.message ?: "Failed to query SMS conversations")
    }
}

/**
 * Card representing an SMS conversation thread with sender avatar, snippet, timestamp, unread
 * badge, and quick actions for toggling read status or deleting the thread.
 */
@Composable
fun ConversationItemCard(
    conversation: SmsConversation,
    onClick: () -> Unit,
    onMarkReadToggle: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
) {
    LabSectionCard(
        title = conversation.address,
        subtitle = "${conversation.messageCount} msg(s) · ${LabFormatters.formatTimestamp(conversation.date, withDate = true)}",
        icon = Icons.Default.Forum,
        tone = if (conversation.unreadCount > 0) LabTone.PRIMARY else LabTone.NEUTRAL,
        modifier = Modifier.clickable(onClick = onClick),
        badge = {
            if (conversation.unreadCount > 0) {
                LabStatusBadge("${conversation.unreadCount} unread", LabTone.PRIMARY)
            }
        },
        headerAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMarkReadToggle, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (conversation.unreadCount > 0) Icons.Default.MarkEmailRead else Icons.Default.MarkEmailUnread,
                        contentDescription = "Toggle Read Status",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onDeleteClick, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, "Delete Thread", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                }
            }
        },
    ) {
        Text(
            text = conversation.snippet,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (conversation.unreadCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
