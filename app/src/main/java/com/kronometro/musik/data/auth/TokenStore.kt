package com.kronometro.musik.data.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.kronometro.musik.data.remote.UserDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AuthSession(
    val token: String,
    val userId: Int,
    val username: String,
    val isAdmin: Boolean,
    val favoritesPlaylistId: Int?
)

class TokenStore(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    val currentToken: String?
        get() = _session.value?.token

    fun saveSession(token: String, user: UserDto, favoritesPlaylistId: Int?) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putInt(KEY_USER_ID, user.id)
            .putString(KEY_USERNAME, user.usuario)
            .putBoolean(KEY_IS_ADMIN, user.esAdmin)
            .apply {
                if (favoritesPlaylistId != null) {
                    putInt(KEY_FAVORITES_PLAYLIST_ID, favoritesPlaylistId)
                } else {
                    remove(KEY_FAVORITES_PLAYLIST_ID)
                }
            }
            .apply()
        _session.value = AuthSession(
            token = token,
            userId = user.id,
            username = user.usuario,
            isAdmin = user.esAdmin,
            favoritesPlaylistId = favoritesPlaylistId
        )
    }

    fun updateUser(user: UserDto, favoritesPlaylistId: Int?) {
        val token = currentToken ?: return
        saveSession(token, user, favoritesPlaylistId)
    }

    fun clear() {
        prefs.edit().clear().apply()
        _session.value = null
    }

    private fun loadSession(): AuthSession? {
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        val userId = prefs.getInt(KEY_USER_ID, -1)
        val username = prefs.getString(KEY_USERNAME, null) ?: return null
        if (userId < 0) return null
        val favId = if (prefs.contains(KEY_FAVORITES_PLAYLIST_ID)) {
            prefs.getInt(KEY_FAVORITES_PLAYLIST_ID, -1).takeIf { it >= 0 }
        } else null
        return AuthSession(
            token = token,
            userId = userId,
            username = username,
            isAdmin = prefs.getBoolean(KEY_IS_ADMIN, false),
            favoritesPlaylistId = favId
        )
    }

    companion object {
        private const val PREFS_NAME = "musik_secure_auth"
        private const val KEY_TOKEN = "bearer_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_IS_ADMIN = "is_admin"
        private const val KEY_FAVORITES_PLAYLIST_ID = "favorites_playlist_id"

        private fun createEncryptedPrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}
