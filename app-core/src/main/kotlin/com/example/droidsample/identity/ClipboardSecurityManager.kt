package com.example.droidsample.identity

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages clipboard copy, metadata inspection, sensitivity flagging (API 33+),
 * and primary clip clearing (API 28+ with API 24-27 fallback).
 */
class ClipboardSecurityManager(
    context: Context
) {
    private val appContext: Context = context.applicationContext
    private val clipboardManager: ClipboardManager? =
        appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    private val _currentClip = MutableStateFlow(readCurrentSnapshot())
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
     * Copies a [uri] to the primary clipboard, optionally flagging it as sensitive on API 33+.
     */
    fun copyUri(
        label: String,
        uri: Uri,
        isSensitive: Boolean = false
    ): Boolean {
        val manager = clipboardManager ?: return false
        val clip = ClipData.newUri(appContext.contentResolver, label, uri)
        if (isSensitive) {
            applySensitiveFlag(clip.description)
        }
        manager.setPrimaryClip(clip)
        _currentClip.value = readCurrentSnapshot()
        return true
    }

    /**
     * Reads metadata and a safe preview of the current primary clipboard entry, or `null` if empty.
     */
    fun readCurrentSnapshot(): ClipboardEntrySnapshot? {
        val manager = clipboardManager ?: return null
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

        val timestampMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            description.timestamp
        } else {
            null
        }

        val rawPreview = if (clip != null && clip.itemCount > 0) {
            val item = clip.getItemAt(0)
            item.text?.toString() ?: item.uri?.toString()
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
            timestampMs = timestampMs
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
