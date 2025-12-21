@file:kotlin.OptIn(ExperimentalTime::class)

package me.echeung.moemoekyun.service

import androidx.annotation.OptIn
import androidx.media3.cast.CastPlayer
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import logcat.logcat
import me.echeung.moemoekyun.domain.radio.interactor.CurrentSong
import me.echeung.moemoekyun.util.ext.launchIO
import me.echeung.moemoekyun.util.ext.songElapsedMs
import me.echeung.moemoekyun.util.ext.withUIContext
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(UnstableApi::class)
class PlaybackPlayer @Inject constructor(player: Player, scope: CoroutineScope, currentSong: CurrentSong) :
    ForwardingSimpleBasePlayer(player) {

    @Volatile private var currentStartTime: Instant? = null

    @Volatile private var currentDuration = 0L

    init {
        scope.launchIO {
            currentSong.songProgressFlow()
                .collectLatest { (startTime, duration) ->
                    currentStartTime = startTime
                    currentDuration = duration ?: 0L
                    withUIContext {
                        invalidateState()
                    }
                }
        }
    }

    override fun getState(): State {
        val state = super.getState()

        // A null start time means the current song's start time hasn't arrived yet,
        // so report no position until then.
        val positionSupplier = currentStartTime?.let {
            val elapsedMs =
                songElapsedMs(it.toEpochMilliseconds(), currentDuration, Clock.System.now().toEpochMilliseconds())
            PositionSupplier.getExtrapolating(elapsedMs, 1f)
        } ?: PositionSupplier.getConstant(C.TIME_UNSET)

        val playlist = state.getPlaylist()
        val updatedPlaylist = playlist.mapIndexed { index, mediaItemData ->
            if (index == state.currentMediaItemIndex) {
                val durationUs = if (currentDuration > 0) {
                    currentDuration.seconds.inWholeMicroseconds
                } else {
                    C.TIME_UNSET
                }
                mediaItemData.buildUpon()
                    .setDurationUs(durationUs)
                    // Pretend this is a non-live, seekable item so the system UI renders a progress
                    // scrubber. Without this, Android suppresses position entirely for live streams.
                    // Actual seeking is blocked via stripped player commands in the session callback.
                    .setLiveConfiguration(null)
                    .setIsSeekable(true)
                    .build()
            } else {
                mediaItemData
            }
        }

        return state.buildUpon()
            .setPlaylist(updatedPlaylist)
            .setContentPositionMs(positionSupplier)
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        // Always seek to the live edge when starting playback, including resuming from pause,
        // so we don't resume from stale buffered data that accumulated while paused.
        if (playWhenReady) {
            logcat { "will seek to default position and start playing (state=$playbackState)" }
            player.seekToDefaultPosition()
        }
        return super.handleSetPlayWhenReady(playWhenReady)
    }
}
