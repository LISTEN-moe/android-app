package me.echeung.moemoekyun.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.onEach
import me.echeung.moemoekyun.R
import me.echeung.moemoekyun.domain.radio.RadioService
import me.echeung.moemoekyun.domain.radio.RadioState
import me.echeung.moemoekyun.domain.user.interactor.GetAuthenticatedUser
import me.echeung.moemoekyun.ui.MainActivity
import me.echeung.moemoekyun.util.AlbumArtUtil
import me.echeung.moemoekyun.util.PreferenceUtil
import me.echeung.moemoekyun.util.ext.collectWithUiContext
import me.echeung.moemoekyun.util.ext.launchIO
import me.echeung.moemoekyun.util.ext.toMediaItem
import me.echeung.moemoekyun.util.ext.updateCurrentMetadata
import me.echeung.moemoekyun.util.ext.withUIContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

const val ACTION_FAVORITE = "action_favorite"
const val ACTION_UNFAVORITE = "action_unfavorite"
const val ACTION_TOGGLE_PLAYBACK = "action_toggle_playback"

@AndroidEntryPoint
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    @Inject
    lateinit var scope: CoroutineScope

    @Inject
    lateinit var preferenceUtil: PreferenceUtil

    @Inject
    lateinit var radioService: RadioService

    @Inject
    lateinit var albumArtUtil: AlbumArtUtil

    @Inject
    lateinit var getAuthenticatedUser: GetAuthenticatedUser

    @Inject
    lateinit var player: PlaybackPlayer

    @Inject
    lateinit var playbackServicePlayerListenerFactory: PlaybackServicePlayerListener.Factory

    @Inject
    lateinit var playbackServiceSessionCallbackFactory: PlaybackServiceSessionCallback.Factory

    @Inject
    lateinit var playbackServiceSessionListener: PlaybackServiceSessionListener

    lateinit var session: MediaLibrarySession

    override fun onCreate() {
        super.onCreate()

        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStop(owner: LifecycleOwner) {
                    if (!player.isPlaying) {
                        radioService.disconnect()
                        stopSelf()
                    }
                }
            },
        )

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(applicationContext)
                .setChannelName(R.string.notification_channel_name)
                .setChannelId(NOTIFICATION_CHANNEL_ID)
                .setNotificationId(1)
                .build()
                .apply {
                    setSmallIcon(R.drawable.ic_icon)
                },
        )

        val favoriteButton =
            CommandButton.Builder(CommandButton.ICON_HEART_UNFILLED)
                .setEnabled(true)
                .setDisplayName(resources.getString(R.string.action_favorite))
                .setSessionCommand(SessionCommand(ACTION_FAVORITE, Bundle.EMPTY))
                .setSlots(CommandButton.SLOT_BACK)
                .build()
        val unfavoriteButton =
            CommandButton.Builder(CommandButton.ICON_HEART_FILLED)
                .setEnabled(true)
                .setDisplayName(resources.getString(R.string.action_unfavorite))
                .setSessionCommand(SessionCommand(ACTION_UNFAVORITE, Bundle.EMPTY))
                .setSlots(CommandButton.SLOT_BACK)
                .build()

        val action = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val clickIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            action,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        setListener(playbackServiceSessionListener)

        // TODO: Investigate if player position can be changed
        // TODO: Investigate if skip next/prev can be remove on Auto
        player.addListener(playbackServicePlayerListenerFactory.create(applicationContext, player))
        session =
            MediaLibrarySession.Builder(this, player, playbackServiceSessionCallbackFactory.create(applicationContext))
                .setSessionActivity(clickIntent)
                .build()

        scope.launchIO {
            val stationItems = combine(
                preferenceUtil.station().asFlow(),
                preferenceUtil.useFallbackStream().asFlow(),
            ) { station, useFallback -> station.toMediaItem(useFallback) }
                .onEach { item ->
                    withUIContext {
                        player.replaceMediaItem(0, item)
                        player.prepare()
                    }
                }

            combine(
                stationItems,
                radioService.state.distinctPlaybackMetadata(),
                albumArtUtil.flow,
                getAuthenticatedUser.asFlow(),
                preferenceUtil.shouldPreferRomaji().asFlow(),
            ) { _, radioState, _, _, _ -> radioState }
                .collectWithUiContext { radioState ->
                    val currentSong = radioState.currentSong

                    if (currentSong == null) {
                        session.player.updateCurrentMetadata {
                            MediaMetadata.Builder()
                                .setTitle(resources.getString(R.string.song_no_name))
                                .setArtist(resources.getString(R.string.app_name))
                                .setArtworkUri(radioState.albumArtUrl?.toUri())
                                .build()
                        }
                        return@collectWithUiContext
                    }

                    if (getAuthenticatedUser.isAuthenticated()) {
                        val commandButtons = if (currentSong.favorited) {
                            listOf(unfavoriteButton)
                        } else {
                            listOf(favoriteButton)
                        }
                        session.setMediaButtonPreferences(commandButtons)
                    } else {
                        session.setMediaButtonPreferences(emptyList())
                    }

                    session.player.updateCurrentMetadata { metadata ->
                        metadata.buildUpon()
                            .setTitle(currentSong.title)
                            .setArtist(currentSong.artists)
                            .setAlbumTitle(currentSong.albums)
                            .setDurationMs(currentSong.durationSeconds.seconds.inWholeMilliseconds.takeIf { it > 0 })
                            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                            .setArtworkUri(radioState.albumArtUrl?.toUri())
                            .setArtworkData(
                                albumArtUtil.getCurrentAlbumArt(500),
                                MediaMetadata.PICTURE_TYPE_FRONT_COVER,
                            )
                            .build()
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_PLAYBACK) {
            if (player.isPlaying) player.pause() else player.play()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        session.player.release()
        session.release()
        scope.cancel()
        super.onDestroy()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session
}

internal fun Flow<RadioState>.distinctPlaybackMetadata(): Flow<RadioState> =
    distinctUntilChangedBy { Triple(it.station, it.currentSong, it.albumArtUrl) }

private const val NOTIFICATION_CHANNEL_ID = "default"
