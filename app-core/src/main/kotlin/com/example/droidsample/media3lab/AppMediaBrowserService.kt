package com.example.droidsample.media3lab

import android.media.MediaDescription
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.os.Bundle
import android.service.media.MediaBrowserService

/**
 * Platform [MediaBrowserService] implementation exposing a sample browsable/playable
 * media hierarchy for system media controllers and Android Auto / Wear clients.
 */
class AppMediaBrowserService : MediaBrowserService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val session = MediaSession(this, "DroidSampleMediaBrowserSession")
        sessionToken = session.sessionToken
        mediaSession = session
        isServiceCreated = true
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        isServiceCreated = false
        super.onDestroy()
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?,
    ): BrowserRoot {
        lastClientPackage = clientPackageName
        val extras = Bundle().apply {
            putBoolean(BrowserRoot.EXTRA_RECENT, rootHints?.getBoolean(BrowserRoot.EXTRA_RECENT) == true)
            putBoolean(BrowserRoot.EXTRA_OFFLINE, false)
            putBoolean(BrowserRoot.EXTRA_SUGGESTED, true)
        }
        return BrowserRoot(ROOT_ID, extras)
    }

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowser.MediaItem>>,
    ) {
        val items = buildSampleCatalog(parentId).toMutableList()
        result.sendResult(items)
    }

    override fun onLoadItem(
        itemId: String,
        result: Result<MediaBrowser.MediaItem>,
    ) {
        val match = buildSampleCatalog(ROOT_ID).firstOrNull { it.mediaId == itemId }
        result.sendResult(match)
    }

    companion object {
        /** Root node identifier returned by [onGetRoot]. */
        const val ROOT_ID: String = "droidsample_root"

        /** Whether [AppMediaBrowserService] is currently active in-process. */
        @Volatile
        var isServiceCreated: Boolean = false
            private set

        /** Last client package name observed in [onGetRoot], if any. */
        @Volatile
        var lastClientPackage: String? = null
            private set

        /**
         * Builds the sample [MediaBrowser.MediaItem] catalog for [parentId] so both
         * [AppMediaBrowserService] and UI diagnostics can inspect the exposed items.
         */
        fun buildSampleCatalog(parentId: String = ROOT_ID): List<MediaBrowser.MediaItem> {
            if (parentId != ROOT_ID) return emptyList()
            return listOf(
                MediaBrowser.MediaItem(
                    MediaDescription.Builder()
                        .setMediaId("sample_hls_stream")
                        .setTitle("Adaptive HLS Sample")
                        .setSubtitle("DroidSample MediaBrowserService")
                        .setDescription("Demonstrates platform MediaBrowserService item")
                        .build(),
                    MediaBrowser.MediaItem.FLAG_PLAYABLE,
                ),
                MediaBrowser.MediaItem(
                    MediaDescription.Builder()
                        .setMediaId("sample_folder_demos")
                        .setTitle("Demo Clips")
                        .setSubtitle("Browsable Category")
                        .build(),
                    MediaBrowser.MediaItem.FLAG_BROWSABLE,
                ),
            )
        }
    }
}
