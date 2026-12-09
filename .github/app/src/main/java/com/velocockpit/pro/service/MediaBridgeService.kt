package com.velocockpit.pro.service

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MediaUiState(
    val title: String = "No Media Playing",
    val artist: String = "Tap Link Audio Below",
    val isPlaying: Boolean = false
)

class MediaBridgeService : NotificationListenerService() {

    companion object {
        private val _mediaState = MutableStateFlow(MediaUiState())
        val mediaState = _mediaState.asStateFlow()
        private var activeController: MediaController? = null

        fun playPause() {
            val state = activeController?.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) {
                activeController?.transportControls?.pause()
            } else {
                activeController?.transportControls?.play()
            }
        }

        fun skipNext() = activeController?.transportControls?.skipToNext()
        fun skipPrevious() = activeController?.transportControls?.skipToPrevious()
    }

    override fun onListenerConnected() {
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val component = ComponentName(this, MediaBridgeService::class.java)

        val updateSessions = { controllers: List<MediaController>? ->
            activeController = controllers?.firstOrNull()
            activeController?.registerCallback(object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = syncState()
                override fun onPlaybackStateChanged(state: PlaybackState?) = syncState()
            })
            syncState()
        }

        manager.addOnActiveSessionsChangedListener(updateSessions, component)
        updateSessions(manager.getActiveSessions(component))
    }

    private fun syncState() {
        val meta = activeController?.metadata
        val playing = activeController?.playbackState?.state == PlaybackState.STATE_PLAYING
        _mediaState.value = MediaUiState(
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Ready to Play",
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Any Music / Podcast App",
            isPlaying = playing
        )
    }
}
