package com.example.droidsample.calling

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Classification of a call log entry mapped from [CallLog.Calls] types.
 */
enum class CallType(val displayName: String) {
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
    VOICEMAIL("Voicemail"),
    REJECTED("Rejected"),
    BLOCKED("Blocked"),
    OTHER("Other");

    companion object {
        fun fromCallLogType(type: Int): CallType = when (type) {
            CallLog.Calls.INCOMING_TYPE -> INCOMING
            CallLog.Calls.OUTGOING_TYPE -> OUTGOING
            CallLog.Calls.MISSED_TYPE -> MISSED
            CallLog.Calls.VOICEMAIL_TYPE -> VOICEMAIL
            CallLog.Calls.REJECTED_TYPE -> REJECTED
            CallLog.Calls.BLOCKED_TYPE -> BLOCKED
            else -> OTHER
        }
    }
}

/**
 * Represents a single entry queried from the device call log.
 */
data class CallLogEntry(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val dateEpochMillis: Long,
    val durationSeconds: Long,
    val type: CallType
) {
    val formattedDuration: String
        get() = CallLogRepository.formatDuration(durationSeconds)

    val displayName: String
        get() = if (!cachedName.isNullOrBlank()) cachedName else number.ifBlank { "Unknown" }
}

/**
 * Diagnostics snapshot for [ContactsContract.SimContacts] and [ContactsContract.Intents] constants.
 */
data class SimContactsDiagnostics(
    val simAccountsSupported: Boolean,
    val simAccountsAction: String?,
    val simAccountCount: Int,
    val simAccountNames: List<String>,
    val status: String,
    val contactIntentConstants: Map<String, String>
)

/**
 * Repository for querying and formatting entries from the Android call log.
 */
object CallLogRepository {

    val PROJECTION = arrayOf(
        CallLog.Calls._ID,
        CallLog.Calls.NUMBER,
        CallLog.Calls.CACHED_NAME,
        CallLog.Calls.DATE,
        CallLog.Calls.DURATION,
        CallLog.Calls.TYPE
    )

    fun hasReadCallLogPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Formats duration in seconds to "HH:mm:ss" or "mm:ss" or "Xs".
     */
    fun formatDuration(seconds: Long): String {
        if (seconds <= 0) return "0s"
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return when {
            hours > 0 -> String.format("%d:%02d:%02d", hours, minutes, secs)
            minutes > 0 -> String.format("%d:%02d", minutes, secs)
            else -> "${secs}s"
        }
    }

    /**
     * Parses a single row from a Cursor containing CallLog.Calls columns.
     */
    fun parseCursorRow(cursor: Cursor): CallLogEntry {
        val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
        val numberIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
        val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
        val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
        val durationIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
        val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)

        val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
        val number = if (numberIdx >= 0) cursor.getString(numberIdx).orEmpty() else ""
        val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
        val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
        val duration = if (durationIdx >= 0) cursor.getLong(durationIdx) else 0L
        val typeRaw = if (typeIdx >= 0) cursor.getInt(typeIdx) else -1

        return CallLogEntry(
            id = id,
            number = number,
            cachedName = name,
            dateEpochMillis = date,
            durationSeconds = duration,
            type = CallType.fromCallLogType(typeRaw)
        )
    }

    /**
     * Queries call logs from ContentResolver.
     */
    suspend fun queryCallLogs(
        context: Context,
        limit: Int = 100
    ): Result<List<CallLogEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!hasReadCallLogPermission(context)) {
                return@runCatching emptyList()
            }

            val entries = mutableListOf<CallLogEntry>()

            val cursor = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val queryArgs = Bundle().apply {
                        putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
                        putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(CallLog.Calls.DATE))
                        putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
                    }
                    context.contentResolver.query(
                        CallLog.Calls.CONTENT_URI,
                        PROJECTION,
                        queryArgs,
                        null
                    )
                } else {
                    context.contentResolver.query(
                        CallLog.Calls.CONTENT_URI,
                        PROJECTION,
                        null,
                        null,
                        "${CallLog.Calls.DATE} DESC"
                    )
                }
            } catch (e: Exception) {
                // Fallback for devices where queryArgs is not supported by ContentProvider
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    PROJECTION,
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )
            }

            cursor?.use { c ->
                var count = 0
                while (c.moveToNext() && count < limit) {
                    entries.add(parseCursorRow(c))
                    count++
                }
            }

            entries
        }
    }

    /**
     * In-memory search and filter for call log entries.
     */
    fun filterEntries(
        entries: List<CallLogEntry>,
        searchQuery: String,
        selectedType: CallType?
    ): List<CallLogEntry> {
        return entries.filter { entry ->
            val matchesQuery = searchQuery.isBlank() ||
                    entry.number.contains(searchQuery, ignoreCase = true) ||
                    (entry.cachedName?.contains(searchQuery, ignoreCase = true) == true)

            val matchesType = selectedType == null || entry.type == selectedType

            matchesQuery && matchesType
        }
    }

    /**
     * Returns the last outgoing call number via [CallLog.Calls.getLastOutgoingCall],
     * or `null` if permission is missing or a [SecurityException] occurs.
     */
    fun getLastOutgoingCall(context: Context): String? {
        if (!hasReadCallLogPermission(context)) {
            return null
        }
        return try {
            CallLog.Calls.getLastOutgoingCall(context).takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * Removes [phoneNumber] from the system blocked numbers list via
     * [BlockedNumberContract.unblock]. Returns the number of deleted rows, or `0` if blocked by
     * permissions or provider restrictions.
     */
    fun unblockNumber(context: Context, phoneNumber: String): Int {
        if (phoneNumber.isBlank()) return 0
        return try {
            BlockedNumberContract.unblock(context, phoneNumber)
        } catch (_: SecurityException) {
            0
        } catch (_: IllegalArgumentException) {
            0
        }
    }

    /**
     * Collects [ContactsContract.SimContacts] account info (API 31+) and
     * [ContactsContract.Intents] constants with [SecurityException] safety.
     */
    fun getSimContactsDiagnostics(context: Context): SimContactsDiagnostics {
        val intentConstants = mapOf(
            "SHOW_OR_CREATE_CONTACT" to ContactsContract.Intents.SHOW_OR_CREATE_CONTACT,
            "INVITE_CONTACT" to ContactsContract.Intents.INVITE_CONTACT,
            "ATTACH_IMAGE" to ContactsContract.Intents.ATTACH_IMAGE,
            "ACTION_VOICE_SEND_MESSAGE_TO_CONTACTS" to ContactsContract.Intents.ACTION_VOICE_SEND_MESSAGE_TO_CONTACTS,
            "CONTACTS_DATABASE_CREATED" to ContactsContract.Intents.CONTACTS_DATABASE_CREATED,
            "EXTRA_CREATE_DESCRIPTION" to ContactsContract.Intents.EXTRA_CREATE_DESCRIPTION,
            "EXTRA_FORCE_CREATE" to ContactsContract.Intents.EXTRA_FORCE_CREATE,
            "EXTRA_RECIPIENT_CONTACT_NAME" to ContactsContract.Intents.EXTRA_RECIPIENT_CONTACT_NAME,
            "EXTRA_RECIPIENT_CONTACT_URI" to ContactsContract.Intents.EXTRA_RECIPIENT_CONTACT_URI,
            "EXTRA_RECIPIENT_CONTACT_CHAT_ID" to ContactsContract.Intents.EXTRA_RECIPIENT_CONTACT_CHAT_ID,
            "SEARCH_SUGGESTION_CLICKED" to ContactsContract.Intents.SEARCH_SUGGESTION_CLICKED,
            "SEARCH_SUGGESTION_CREATE_CONTACT_CLICKED" to ContactsContract.Intents.SEARCH_SUGGESTION_CREATE_CONTACT_CLICKED,
            "SEARCH_SUGGESTION_DIAL_NUMBER_CLICKED" to ContactsContract.Intents.SEARCH_SUGGESTION_DIAL_NUMBER_CLICKED,
            "METADATA_ACCOUNT_TYPE" to ContactsContract.Intents.METADATA_ACCOUNT_TYPE,
            "METADATA_MIMETYPE" to ContactsContract.Intents.METADATA_MIMETYPE
        )

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return SimContactsDiagnostics(
                simAccountsSupported = false,
                simAccountsAction = null,
                simAccountCount = 0,
                simAccountNames = emptyList(),
                status = "Requires API 31 (S)",
                contactIntentConstants = intentConstants
            )
        }

        val action = ContactsContract.SimContacts.ACTION_SIM_ACCOUNTS_CHANGED
        return try {
            val accounts = ContactsContract.SimContacts.getSimAccounts(context.contentResolver)
            SimContactsDiagnostics(
                simAccountsSupported = true,
                simAccountsAction = action,
                simAccountCount = accounts.size,
                simAccountNames = accounts.mapNotNull { it.accountName },
                status = "OK",
                contactIntentConstants = intentConstants
            )
        } catch (_: SecurityException) {
            SimContactsDiagnostics(
                simAccountsSupported = true,
                simAccountsAction = action,
                simAccountCount = 0,
                simAccountNames = emptyList(),
                status = "SecurityException",
                contactIntentConstants = intentConstants
            )
        } catch (_: IllegalArgumentException) {
            SimContactsDiagnostics(
                simAccountsSupported = true,
                simAccountsAction = action,
                simAccountCount = 0,
                simAccountNames = emptyList(),
                status = "Unavailable",
                contactIntentConstants = intentConstants
            )
        }
    }

    /**
     * Returns a catalog of [ContactsContract] action constants with appropriate API guards.
     */
    fun getContactsContractActionsCatalog(): Map<String, String> {
        val actions = mutableMapOf(
            "ACTION_QUICK_CONTACT" to ContactsContract.QuickContact.ACTION_QUICK_CONTACT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            actions["ACTION_SET_DEFAULT_ACCOUNT"] = ContactsContract.Settings.ACTION_SET_DEFAULT_ACCOUNT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            actions["ACTION_MOVE_CONTACTS_TO_DEFAULT_ACCOUNT"] =
                ContactsContract.RawContacts.DefaultAccount.ACTION_MOVE_CONTACTS_TO_DEFAULT_ACCOUNT
        }
        return actions
    }

    /**
     * Observes the device call log reactively using a [ContentObserver] on [CallLog.Calls.CONTENT_URI].
     *
     * Emits the latest list immediately and refreshes automatically whenever a call ends
     * or the system call log changes.
     */
    fun observeCallLogs(
        context: Context,
        limit: Int = 100,
    ): Flow<List<CallLogEntry>> = callbackFlow {
        val appContext = context.applicationContext
        val refresh: () -> Unit = {
            launch(Dispatchers.IO) {
                val entries = queryCallLogs(appContext, limit).getOrDefault(emptyList())
                trySend(entries)
            }
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refresh()
            }
        }

        refresh()
        if (hasReadCallLogPermission(appContext)) {
            runCatching {
                appContext.contentResolver.registerContentObserver(
                    CallLog.Calls.CONTENT_URI,
                    true,
                    observer,
                )
            }
        }

        awaitClose {
            runCatching { appContext.contentResolver.unregisterContentObserver(observer) }
        }
    }

}
