package com.kronometro.musik.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.kronometro.musik.MainActivity
import com.kronometro.musik.MusikApplication
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class MusikPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var bitmapExecutor: ListeningExecutorService? = null

    override fun onCreate() {
        super.onCreate()
        val container = (application as MusikApplication).container

        val httpFactory = AuthHttpDataSourceFactory { container.tokenStore.currentToken }
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                container.audioEffectsController.attachToAudioSession(audioSessionId)
            }
        })
        container.audioEffectsController.attachPlayer(player)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val executor = MoreExecutors.listeningDecorator(Executors.newCachedThreadPool())
        bitmapExecutor = executor
        val bitmapLoader = DataSourceBitmapLoader(executor, dataSourceFactory)

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(bitmapLoader)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player != null && !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        (application as? MusikApplication)?.container?.audioEffectsController?.detachPlayer()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        bitmapExecutor?.shutdown()
        bitmapExecutor = null
        super.onDestroy()
    }
}

@OptIn(UnstableApi::class)
private class AuthHttpDataSourceFactory(
    private val tokenProvider: () -> String?
) : HttpDataSource.Factory {

    private val baseFactory = DefaultHttpDataSource.Factory()
        .setUserAgent("MusikAndroid/1.0")
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(30_000)
        .setAllowCrossProtocolRedirects(true)

    override fun createDataSource(): HttpDataSource {
        val dataSource = baseFactory.createDataSource()
        return object : HttpDataSource by dataSource {
            override fun open(dataSpec: DataSpec): Long {
                val token = tokenProvider()
                val host = dataSpec.uri.host
                if (!token.isNullOrBlank() && host.equals("kronometro.servegame.com", ignoreCase = true)) {
                    dataSource.setRequestProperty("Authorization", "Bearer $token")
                }
                return dataSource.open(dataSpec)
            }

            override fun addTransferListener(transferListener: TransferListener) {
                dataSource.addTransferListener(transferListener)
            }
        }
    }

    override fun setDefaultRequestProperties(defaultRequestProperties: Map<String, String>): HttpDataSource.Factory {
        baseFactory.setDefaultRequestProperties(defaultRequestProperties)
        return this
    }
}
