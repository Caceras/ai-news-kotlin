package com.caceras.aibrief.ui.components

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.caceras.aibrief.MainActivity
import java.io.File

/** A single playback session across navigation, screen locks and activity recreation. */
@androidx.annotation.OptIn(UnstableApi::class)
class AudioService : MediaSessionService() {
    // Service callbacks and controller attachment run on the main thread.
    // Reconnect after activity recreation without starting a service for
    // someone who has never asked to listen.
    companion object {
        internal var running = false
            private set
    }

    private lateinit var session: MediaSession
    private lateinit var files: SimpleCache

    override fun onCreate() {
        super.onCreate()
        files = SimpleCache(File(cacheDir, "recordings"), LeastRecentlyUsedCacheEvictor(96L * 1024 * 1024),
            StandaloneDatabaseProvider(this))
        val data = CacheDataSource.Factory().setCache(files)
            .setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory().setUserAgent("AI Brief"))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val attributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(data))
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(15_000)
            .setSeekForwardIncrementMs(15_000)
            .build()
        val launch = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player).setSessionActivity(launch).build()
        running = true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session.takeIf { controllerInfo.packageName == packageName || controllerInfo.isTrusted }

    override fun onDestroy() {
        running = false
        session.player.release()
        session.release()
        files.release()
        super.onDestroy()
    }
}
