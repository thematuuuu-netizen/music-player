package com.spike.glass.app.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.spike.glass.app.MainActivity
import com.spike.glass.app.R
import com.spike.glass.design.player.BassEnergyTracker

/**
 * Hosts the app's single Media3 player and session beyond Activity visibility.
 * API/lifecycle checked against androidx/media tag 1.11.1, commit
 * 8c6678b657ede1e7883fc164ef73ed483c7796c3: MediaSessionService.java (service lifecycle,
 * onGetSession, idle-notification mode), MediaSession.java (sessionActivity), and
 * DefaultMediaNotificationProvider.java (actions, metadata artwork, CacheBitmapLoader +
 * SizeLimitedBitmapLoader at the platform notification icon bound, lines 340-353, 647-667).
 */
@OptIn(UnstableApi::class)
class PlaybackSessionService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession

    private val sessionCallback = object : MediaSession.Callback() {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val builder = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            val hints = controller.connectionHints
            val isOwnController = try {
                hints?.getBoolean(
                    PlaybackSessionService.OWN_CONTROLLER_CONNECTION_HINT_KEY,
                    false,
                ) == true
            } catch (_: Exception) {
                true
            }
            // A same-package controller without our marker is the media notification controller:
            // deny it the timeline so the platform session does not copy the whole queue to it.
            // Marked own controller, unreadable hints, and external controllers keep today's
            // commands exactly, so queue restore through the app controller cannot break.
            if (
                controller.packageName == this@PlaybackSessionService.packageName &&
                hints != null &&
                !isOwnController
            ) {
                val defaultCommands = if (controller.isTrusted) {
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                } else {
                    MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_PLAYER_COMMANDS
                }
                builder.setAvailablePlayerCommands(
                    defaultCommands.buildUpon().remove(Player.COMMAND_GET_TIMELINE).build(),
                )
            }
            return builder.build()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val processor = pendingAudioProcessor ?: EqAndBassAudioProcessor(
            bassTrackerProvider = { sharedBassTracker },
            onTrackerSampleRateChanged = { sr ->
                if (sr > 0) {
                    sharedBassTracker = BassEnergyTracker(sr)
                }
            },
        )
        pendingAudioProcessor = null

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                // Keep the app's PCM16 EQ processor but delegate playback rate/pitch to AudioTrack
                // instead of routing live changes through SonicAudioProcessor's software stretcher.
                .setEnableAudioOutputPlaybackParameters(true)
                .setAudioProcessors(arrayOf(processor))
                .build()
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(SyntheticMediaDataSourceFactory(this))

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(
                Media3AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .build()

        val activityIntent = Intent(this, MainActivity::class.java)
            .setAction(ACTION_OPEN_NOW_PLAYING)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val sessionActivity = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_NOW_PLAYING,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player)
            .setCallback(sessionCallback)
            .setSessionActivity(sessionActivity)
            .build()

        setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER)
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.playback_notification_channel)
            .build()
            .apply { setSmallIcon(R.drawable.ic_music_notification) }
        setMediaNotificationProvider(notificationProvider)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onDestroy() {
        session.release()
        player.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_OPEN_NOW_PLAYING = "com.spike.glass.app.OPEN_NOW_PLAYING"

        /** App-namespaced connection-hints marker set only on the app's own MediaController. */
        const val OWN_CONTROLLER_CONNECTION_HINT_KEY = "com.spike.glass.OWN_CONTROLLER"
        private const val REQUEST_OPEN_NOW_PLAYING = 41
        private const val NOTIFICATION_CHANNEL_ID = "music_playback"

        @Volatile
        var sharedBassTracker: BassEnergyTracker = BassEnergyTracker(44_100)

        @Volatile
        private var pendingAudioProcessor: EqAndBassAudioProcessor? = null

        /** Installed before the MediaController binds so playback keeps the existing EQ chain. */
        fun installAudioProcessor(processor: EqAndBassAudioProcessor) {
            pendingAudioProcessor = processor
        }
    }
}
