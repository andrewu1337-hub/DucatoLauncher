package com.ducato.launcher.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveMediaInfo(
    val trackTitle: String = "",
    val isPlaying: Boolean = false
)

/**
 * Official Android MediaSession listener (works on Android 14-16 / Pixel 10a with YouTube Music,
 * Spotify, Yandex Music, Apple Music, Telegram, Browser, etc.).
 * Requires user to enable Notification Access once for Ducato Launcher.
 */
class DucatoMediaListenerService : NotificationListenerService() {

    private var sessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishFromController(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishFromController(activeController)
        }
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        attachSessionManager()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        detachSessionManager()
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        detachSessionManager()
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        refreshNow()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        refreshNow()
    }

    private fun attachSessionManager() {
        runCatching {
            val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
            sessionManager = mgr
            val cn = ComponentName(this, DucatoMediaListenerService::class.java)
            mgr.addOnActiveSessionsChangedListener(sessionsChangedListener, cn)
            bindBestController(mgr.getActiveSessions(cn))
        }
    }

    private fun detachSessionManager() {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        sessionManager = null
    }

    fun refreshNow() {
        runCatching {
            val mgr = sessionManager ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager) ?: return
            val cn = ComponentName(this, DucatoMediaListenerService::class.java)
            bindBestController(mgr.getActiveSessions(cn))
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        val chosen = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.metadata != null
        } ?: controllers.firstOrNull()

        if (chosen?.sessionToken != activeController?.sessionToken) {
            runCatching { activeController?.unregisterCallback(controllerCallback) }
            activeController = chosen
            runCatching { activeController?.registerCallback(controllerCallback) }
        }
        publishFromController(chosen)
    }

    private fun publishFromController(controller: MediaController?) {
        if (controller == null) {
            _mediaState.value = LiveMediaInfo()
            return
        }
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val formatted = when {
            artist.isNotBlank() && title.isNotBlank() -> "$artist — $title"
            title.isNotBlank() -> title
            artist.isNotBlank() -> artist
            else -> ""
        }
        val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        _mediaState.value = LiveMediaInfo(trackTitle = formatted, isPlaying = playing)
    }

    fun sendControl(action: String): Boolean {
        val ctrl = activeController ?: return false
        return runCatching {
            when (action) {
                "next" -> ctrl.transportControls.skipToNext()
                "prev" -> ctrl.transportControls.skipToPrevious()
                "play_pause" -> {
                    if (ctrl.playbackState?.state == PlaybackState.STATE_PLAYING) {
                        ctrl.transportControls.pause()
                    } else {
                        ctrl.transportControls.play()
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        private val _mediaState = MutableStateFlow(LiveMediaInfo())
        val mediaState: StateFlow<LiveMediaInfo> = _mediaState.asStateFlow()

        @Volatile
        private var instance: DucatoMediaListenerService? = null

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return flat.contains(context.packageName)
        }

        fun refreshFromUi(context: Context) {
            if (!isPermissionGranted(context)) return
            instance?.refreshNow() ?: runCatching {
                val mgr = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
                val cn = ComponentName(context, DucatoMediaListenerService::class.java)
                val list = mgr.getActiveSessions(cn)
                val ctrl = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                    ?: list.firstOrNull { it.metadata != null }
                    ?: list.firstOrNull()
                if (ctrl != null) {
                    val meta = ctrl.metadata
                    val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                        ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                        ?: ""
                    val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                        ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                        ?: ""
                    val formatted = when {
                        artist.isNotBlank() && title.isNotBlank() -> "$artist — $title"
                        title.isNotBlank() -> title
                        artist.isNotBlank() -> artist
                        else -> ""
                    }
                    val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
                    _mediaState.value = LiveMediaInfo(trackTitle = formatted, isPlaying = playing)
                }
            }
        }

        fun dispatchTransport(action: String): Boolean = instance?.sendControl(action) == true
    }
}
