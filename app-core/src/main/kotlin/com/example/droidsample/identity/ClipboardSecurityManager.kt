package com.example.droidsample.identity

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.view.textclassifier.TextClassifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages clipboard copy (plain text, HTML, Intent, URI, multi-item), metadata inspection,
 * MIME filtering, sensitivity flagging (API 33+), and primary clip clearing (API 28+ with fallback).
 */
class ClipboardSecurityManager(
    context: Context
) {
    private val appContext: Context = context.applicationContext
    private val clipboardManager: ClipboardManager? =
        appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    private val _currentClip = MutableStateFlow(readCurrentSnapshot())
    /** Live [StateFlow] of the current [ClipboardEntrySnapshot]. */
    val currentClip: StateFlow<ClipboardEntrySnapshot?> = _currentClip.asStateFlow()

    private var isObserving = false

    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        _currentClip.value = readCurrentSnapshot()
    }

    /**
     * Registers a listener on [ClipboardManager] to keep [currentClip] updated.
     */
    fun startObserving() {
        val manager = clipboardManager ?: return
        if (!isObserving) {
            manager.addPrimaryClipChangedListener(clipChangedListener)
            isObserving = true
        }
        _currentClip.value = readCurrentSnapshot()
    }

    /**
     * Unregisters the clipboard change listener.
     */
    fun stopObserving() {
        val manager = clipboardManager ?: return
        if (isObserving) {
            manager.removePrimaryClipChangedListener(clipChangedListener)
            isObserving = false
        }
    }

    /**
     * Copies plain [text] to the primary clipboard.
     * When [isSensitive] is `true`, marks [ClipDescription.EXTRA_IS_SENSITIVE] on API 33+
     * so system clipboard previews mask passwords or OTPs.
     */
    fun copyText(
        label: String,
        text: String,
        isSensitive: Boolean = false
    ): Boolean {
        val manager = clipboardManager ?: return false
        val clip = ClipData.newPlainText(label, text)
        if (isSensitive) {
            applySensitiveFlag(clip.description)
        }
        manager.setPrimaryClip(clip)
        _currentClip.value = readCurrentSnapshot()
        return true
    }

    /**
     * Copies HTML-formatted content via [ClipData.newHtmlText].
     */
    fun copyHtmlText(
        label: String,
        plainText: String,
        htmlText: String,
        isSensitive: Boolean = false,
    ): Boolean {
        val manager = clipboardManager ?: return false
        val clip = ClipData.newHtmlText(label, plainText, htmlText)
        if (isSensitive) applySensitiveFlag(clip.description)
        manager.setPrimaryClip(clip)
        _currentClip.value = readCurrentSnapshot()
        return true
    }

    /**
     * Copies an [Intent] via [ClipData.newIntent].
     */
    fun copyIntent(
        label: String,
        intent: Intent,
        isSensitive: Boolean = false,
    ): Boolean {
        val manager = clipboardManager ?: return false
        val clip = ClipData.newIntent(label, intent)
        if (isSensitive) applySensitiveFlag(clip.description)
        manager.setPrimaryClip(clip)
        _currentClip.value = readCurrentSnapshot()
        return true
    }

    /**
     * Copies a [uri] via [ClipData.newUri] (or [ClipData.newRawUri] when [raw] is `true`).
     */
    fun copyUri(
        label: String,
        uri: Uri,
        isSensitive: Boolean = false,
        raw: Boolean = false,
    ): Boolean {
        val manager = clipboardManager ?: return false
        val clip = if (raw) {
            ClipData.newRawUri(label, uri)
        } else {
            ClipData.newUri(appContext.contentResolver, label, uri)
        }
        if (isSensitive) {
            applySensitiveFlag(clip.description)
        }
        manager.setPrimaryClip(clip)
        _currentClip.value = readCurrentSnapshot()
        return true
    }

    /**
     * Copies a multi-item [ClipData] using [ClipData.addItem].
     */
    fun copyMultiItemText(
        label: String,
        primaryText: String,
        secondaryText: String,
        isSensitive: Boolean = false,
    ): Boolean {
        val manager = clipboardManager ?: return false
        val clip = ClipData.newPlainText(label, primaryText)
        clip.addItem(ClipData.Item(secondaryText))
        if (isSensitive) applySensitiveFlag(clip.description)
        manager.setPrimaryClip(clip)
        _currentClip.value = readCurrentSnapshot()
        return true
    }

    /**
     * Checks whether the current primary clip matches [mimeType] via [ClipDescription.hasMimeType].
     */
    fun hasMimeType(mimeType: String): Boolean {
        val desc = clipboardManager?.primaryClipDescription ?: return false
        return desc.hasMimeType(mimeType)
    }

    /**
     * Filters the current primary clip's MIME types against [mimePattern] via [ClipDescription.filterMimeTypes].
     */
    fun filterMimeTypes(mimePattern: String): List<String> {
        val desc = clipboardManager?.primaryClipDescription ?: return emptyList()
        return desc.filterMimeTypes(mimePattern)?.toList().orEmpty()
    }

    /**
     * Compares two MIME types (supporting wildcards) via [ClipDescription.compareMimeTypes].
     */
    fun compareMimeTypes(mimeType: String, desiredMimeType: String): Boolean =
        ClipDescription.compareMimeTypes(mimeType, desiredMimeType)

    /**
     * Reads metadata and a safe preview of the current primary clipboard entry, or `null` if empty.
     */
    fun readCurrentSnapshot(): ClipboardEntrySnapshot? {
        val manager = clipboardManager ?: return null
        val hasPrimary = manager.hasPrimaryClip()
        @Suppress("DEPRECATION")
        val hasText = manager.hasText()
        val description = manager.primaryClipDescription ?: return null
        val clip = manager.primaryClip

        val mimeTypes = (0 until description.mimeTypeCount).map { index ->
            description.getMimeType(index)
        }

        val isSensitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) ?: false
        } else {
            false
        }

        val isRemote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            description.extras?.getBoolean(ClipDescription.EXTRA_IS_REMOTE_DEVICE, false) ?: false
        } else {
            false
        }

        val timestampMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            description.timestamp
        } else {
            null
        }

        val isStyledText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            description.isStyledText
        } else {
            false
        }

        val classificationStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            description.classificationStatus
        } else {
            null
        }

        val confidenceEmail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { description.getConfidenceScore(TextClassifier.TYPE_EMAIL) }.getOrNull()
        } else {
            null
        }

        val rawPreview = if (clip != null && clip.itemCount > 0) {
            val item = clip.getItemAt(0)
            item.text?.toString()
                ?: item.htmlText
                ?: item.uri?.toString()
                ?: item.intent?.toUri(0)
        } else {
            null
        }

        val textPreview = when {
            isSensitive -> REDACTED_PREVIEW
            rawPreview == null -> null
            rawPreview.length > MAX_PREVIEW_LENGTH -> rawPreview.take(MAX_PREVIEW_LENGTH) + "…"
            else -> rawPreview
        }

        return ClipboardEntrySnapshot(
            textPreview = textPreview,
            mimeTypes = mimeTypes,
            isSensitive = isSensitive,
            timestampMs = timestampMs,
            label = description.label?.toString(),
            isStyledText = isStyledText,
            isRemoteDevice = isRemote,
            classificationStatus = classificationStatus,
            confidenceScoreEmail = confidenceEmail,
            hasPrimaryClip = hasPrimary,
            hasText = hasText,
        )
    }

    /**
     * Clears the primary clipboard using [ClipboardManager.clearPrimaryClip] on API 28+,
     * or overwrites with an empty clip on API 24–27.
     */
    fun clearPrimaryClip(): Boolean {
        val manager = clipboardManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.clearPrimaryClip()
        } else {
            manager.setPrimaryClip(ClipData.newPlainText("", ""))
        }
        _currentClip.value = readCurrentSnapshot()
        return true
    }

    /**
     * Formats a [ClipDescription] classification status integer into a readable label.
     */
    fun classificationStatusLabel(status: Int?): String = when {
        status == null -> "Unavailable (< API 31)"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && status == ClipDescription.CLASSIFICATION_COMPLETE -> "COMPLETE"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && status == ClipDescription.CLASSIFICATION_NOT_COMPLETE -> "NOT_COMPLETE"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && status == ClipDescription.CLASSIFICATION_NOT_PERFORMED -> "NOT_PERFORMED"
        else -> "UNKNOWN ($status)"
    }

    /**
     * Returns standard [ClipDescription] MIME type constants for quick inspection/filtering.
     */
    fun standardMimeTypes(): List<String> = listOf(
        ClipDescription.MIMETYPE_TEXT_PLAIN,
        ClipDescription.MIMETYPE_TEXT_HTML,
        ClipDescription.MIMETYPE_TEXT_INTENT,
        ClipDescription.MIMETYPE_TEXT_URILIST,
        ClipDescription.MIMETYPE_UNKNOWN,
    )

    private fun applySensitiveFlag(description: ClipDescription) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val extras = description.extras?.let { PersistableBundle(it) } ?: PersistableBundle()
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            description.extras = extras
        }
    }

    companion object {
        private const val MAX_PREVIEW_LENGTH = 64
        private const val REDACTED_PREVIEW = "•••• (sensitive)"
    }
}
