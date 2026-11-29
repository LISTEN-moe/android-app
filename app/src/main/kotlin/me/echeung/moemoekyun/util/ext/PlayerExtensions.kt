package me.echeung.moemoekyun.util.ext

import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player

fun Player.updateCurrentMetadata(update: (MediaMetadata) -> MediaMetadata) {
    val item = currentMediaItem ?: return
    val metadata = update(item.mediaMetadata)
    if (metadata != item.mediaMetadata) {
        replaceMediaItem(currentMediaItemIndex, item.buildUpon().setMediaMetadata(metadata).build())
    }
}
