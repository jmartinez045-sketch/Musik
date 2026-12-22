package com.kronometro.musik.data.remote

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.kronometro.musik.data.auth.TokenStore
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class NetworkModule(
    context: Context,
    private val tokenStore: TokenStore
) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val isApiHost = original.url.host.equals("kronometro.servegame.com", ignoreCase = true)
        val action = original.url.queryParameter("accion")
        val isAuthFree = action == "login" || action == "registro"
        val token = tokenStore.currentToken

        val request = if (isApiHost && !isAuthFree && !token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }

        val response = chain.proceed(request)
        if (response.code == 401 && isApiHost && !isAuthFree) {
            tokenStore.clear()
        }
        response
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val apiService: MusikApiService = Retrofit.Builder()
        .baseUrl(ApiConfig.API_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(MusikApiService::class.java)

    val imageLoader: ImageLoader = ImageLoader.Builder(context)
        .okHttpClient(okHttpClient)
        .memoryCache {
            MemoryCache.Builder(context)
                .maxSizePercent(0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("cover_cache"))
                .maxSizeBytes(128L * 1024L * 1024L)
                .build()
        }
        .respectCacheHeaders(true)
        .build()

    fun parseErrorMessage(response: Response<*>): String {
        val raw = try {
            response.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        if (!raw.isNullOrBlank()) {
            try {
                val parsed = json.decodeFromString<ApiErrorResponse>(raw)
                if (!parsed.msg.isNullOrBlank()) return parsed.msg
                if (!parsed.error.isNullOrBlank()) return parsed.error
            } catch (_: Exception) {
            }
        }
        return when (response.code()) {
            401 -> "Sesión no válida o caducada. Inicia sesión de nuevo."
            403 -> "No tienes permiso para acceder a este recurso."
            404 -> "Recurso no encontrado."
            429 -> "Demasiados intentos. Espera unos minutos."
            503 -> "Servicio temporalmente no disponible."
            else -> "Error del servidor (${response.code()})"
        }
    }
}
