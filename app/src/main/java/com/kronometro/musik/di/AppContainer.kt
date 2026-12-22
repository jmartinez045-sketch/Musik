package com.kronometro.musik.di

import android.content.Context
import com.kronometro.musik.data.MusikRepository
import com.kronometro.musik.data.auth.TokenStore
import com.kronometro.musik.data.local.MusikDatabase
import com.kronometro.musik.data.offline.OfflineDownloadManager
import com.kronometro.musik.data.remote.NetworkModule
import com.kronometro.musik.jam.JamManager
import com.kronometro.musik.player.AudioEffectsController
import com.kronometro.musik.player.PlayerController
import com.kronometro.musik.sensors.ShakeDetector

/**
 * Contenedor de inyección de dependencias de la aplicación (patrón AppContainer).
 * Centraliza la creación y ciclo de vida de los repositorios, fuentes de datos y controladores.
 */
interface AppContainer {
    val tokenStore: TokenStore
    val networkModule: NetworkModule
    val database: MusikDatabase
    val downloadManager: OfflineDownloadManager
    val repository: MusikRepository
    val audioEffectsController: AudioEffectsController
    val playerController: PlayerController
    val jamManager: JamManager
    val shakeDetector: ShakeDetector
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val appContext = context.applicationContext

    override val tokenStore: TokenStore by lazy {
        TokenStore(appContext)
    }

    override val networkModule: NetworkModule by lazy {
        NetworkModule(appContext, tokenStore)
    }

    override val database: MusikDatabase by lazy {
        MusikDatabase.create(appContext)
    }

    override val downloadManager: OfflineDownloadManager by lazy {
        OfflineDownloadManager(
            context = appContext,
            okHttpClient = networkModule.okHttpClient,
            dao = database.musikDao()
        )
    }

    override val repository: MusikRepository by lazy {
        MusikRepository(
            api = networkModule.apiService,
            network = networkModule,
            tokenStore = tokenStore,
            dao = database.musikDao()
        )
    }

    override val audioEffectsController: AudioEffectsController by lazy {
        AudioEffectsController(appContext)
    }

    override val playerController: PlayerController by lazy {
        PlayerController(appContext)
    }

    override val jamManager: JamManager by lazy {
        JamManager(appContext, playerController)
    }

    override val shakeDetector: ShakeDetector by lazy {
        ShakeDetector(appContext).apply {
            setOnShakeListener { playerController.skipNext() }
        }
    }
}
