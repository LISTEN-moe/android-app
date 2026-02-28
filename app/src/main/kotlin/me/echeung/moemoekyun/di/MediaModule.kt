package me.echeung.moemoekyun.di

import android.content.Context
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import dagger.Module
import dagger.Provides
import dagger.Reusable
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ServiceComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import me.echeung.moemoekyun.service.PlaybackMediaItemConverter
import me.echeung.moemoekyun.service.VisualizerAudioProcessor
import me.echeung.moemoekyun.util.ext.audioManager
import me.echeung.moemoekyun.util.system.NetworkUtil

@Module
@OptIn(UnstableApi::class)
@InstallIn(ServiceComponent::class)
object MediaModule {

    @Provides
    fun audioManager(@ApplicationContext context: Context): AudioManager = context.audioManager

    @Provides
    @Reusable
    fun audioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    @Provides
    fun dataSourceFactory(@ApplicationContext context: Context): DefaultDataSource.Factory = DefaultDataSource.Factory(
        context,
        DefaultHttpDataSource.Factory()
            .setUserAgent(NetworkUtil.userAgent),
    )

    @Provides
    fun progressiveMediaSourceFactory(dataSourceFactory: DefaultDataSource.Factory): ProgressiveMediaSource.Factory =
        ProgressiveMediaSource.Factory(dataSourceFactory, DefaultExtractorsFactory())

    @Provides
    @Reusable
    fun renderersFactory(
        @ApplicationContext context: Context,
        visualizerAudioProcessor: VisualizerAudioProcessor,
    ): RenderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = DefaultAudioSink.Builder(context)
            .setAudioProcessors(arrayOf(visualizerAudioProcessor))
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioTrackPlaybackParams)
            .build()
    }

    @Provides
    @Reusable
    fun exoPlayer(
        @ApplicationContext context: Context,
        progressiveMediaSourceFactory: ProgressiveMediaSource.Factory,
        audioAttributes: AudioAttributes,
        renderersFactory: RenderersFactory,
    ): Player = ExoPlayer.Builder(context, renderersFactory)
        .setMediaSourceFactory(progressiveMediaSourceFactory)
        .setAudioAttributes(audioAttributes, true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    @Provides
    fun defaultMediaItemConverter(): DefaultMediaItemConverter = DefaultMediaItemConverter()

    @Provides
    fun remotePlayer(
        @ApplicationContext context: Context,
        mediaItemConverter: PlaybackMediaItemConverter,
    ): RemoteCastPlayer = RemoteCastPlayer.Builder(context)
        .setMediaItemConverter(mediaItemConverter)
        .build()

    @Provides
    fun castPlayer(
        @ApplicationContext context: Context,
        exoPlayer: ExoPlayer,
        remotePlayer: RemoteCastPlayer,
    ): CastPlayer = CastPlayer.Builder(context)
        .setLocalPlayer(exoPlayer)
        .setRemotePlayer(remotePlayer)
        .build()
}
