package me.echeung.moemoekyun.service

import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER
import androidx.media3.common.util.UnstableApi
import com.google.android.gms.cast.MediaQueueItem
import logcat.LogPriority
import logcat.logcat
import me.echeung.moemoekyun.util.AlbumArtUtil
import me.echeung.moemoekyun.util.PreferenceUtil
import me.echeung.moemoekyun.util.ext.toMediaItem
import javax.inject.Inject

@UnstableApi
class PlaybackMediaItemConverter @Inject constructor(
    private val preferenceUtil: PreferenceUtil,
    private val albumArtUtil: AlbumArtUtil,
    private val delegate: DefaultMediaItemConverter,
) : MediaItemConverter {

    override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
        // The receiver plays a continuous station. Only the local session needs the song duration.
        val metadata = mediaItem.mediaMetadata.buildUpon().setDurationMs(null).build()
        return delegate.toMediaQueueItem(mediaItem.buildUpon().setMediaMetadata(metadata).build())
    }

    override fun toMediaItem(mediaQueueItem: MediaQueueItem): MediaItem {
        // An incomplete queue item during a station switch still needs a playable URI for handoff.
        if (mediaQueueItem.media == null) {
            logcat(LogPriority.WARN) { "MediaQueueItem.media is null" }
            return preferenceUtil.station().get().toMediaItem(preferenceUtil.useFallbackStream().get())
        }
        val item = delegate.toMediaItem(mediaQueueItem)
        val artwork = albumArtUtil.getCurrentAlbumArt(500) ?: return item
        val metadata = item.mediaMetadata.buildUpon().setArtworkData(artwork, PICTURE_TYPE_FRONT_COVER).build()
        return item.buildUpon().setMediaMetadata(metadata).build()
    }
}
