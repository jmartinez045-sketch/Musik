package com.kronometro.musik.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EqBandInfo(
    val index: Int,
    val centerFreqHz: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int,
    val currentLevelMb: Int
)

data class AudioOutputDeviceUi(
    val id: Int,
    val name: String,
    val typeLabel: String,
    val deviceInfo: AudioDeviceInfo
)

data class AudioSettingsUiState(
    val eqSupported: Boolean = false,
    val eqEnabled: Boolean = false,
    val presets: List<String> = emptyList(),
    val selectedPresetIndex: Int = -1,
    val bands: List<EqBandInfo> = emptyList(),
    val bassBoostSupported: Boolean = false,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0, // de 0 a 1000
    val outputDevices: List<AudioOutputDeviceUi> = emptyList(),
    val selectedOutputDeviceId: Int? = null
)

@OptIn(UnstableApi::class)
class AudioEffectsController(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("musik_audio_settings", Context.MODE_PRIVATE)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private val _state = MutableStateFlow(AudioSettingsUiState())
    val state: StateFlow<AudioSettingsUiState> = _state.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshOutputDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val selectedId = _state.value.selectedOutputDeviceId
            refreshOutputDevices()
            if (selectedId != null && _state.value.outputDevices.none { it.id == selectedId }) {
                selectOutputDevice(null)
            }
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        refreshOutputDevices()
    }

    fun attachPlayer(exoPlayer: ExoPlayer) {
        player = exoPlayer
        applySelectedOutputDevice()
        if (exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET && exoPlayer.audioSessionId != 0) {
            attachToAudioSession(exoPlayer.audioSessionId)
        }
    }

    fun detachPlayer() {
        releaseEffects()
        player = null
        currentSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        if (audioSessionId == currentSessionId && equalizer != null) return

        releaseEffects()
        currentSessionId = audioSessionId

        val eqEnabledPref = prefs.getBoolean(KEY_EQ_ENABLED, false)
        val presetPref = prefs.getInt(KEY_EQ_PRESET, -1)
        val bassEnabledPref = prefs.getBoolean(KEY_BASS_ENABLED, false)
        val bassStrengthPref = prefs.getInt(KEY_BASS_STRENGTH, 0).coerceIn(0, 1000)

        var eqSupported = false
        var presets = emptyList<String>()
        var bands = emptyList<EqBandInfo>()
        var activePreset = presetPref

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            eqSupported = true

            val numPresets = eq.numberOfPresets.toInt()
            presets = (0 until numPresets).map { eq.getPresetName(it.toShort()) }

            if (activePreset in 0 until numPresets) {
                eq.usePreset(activePreset.toShort())
            } else {
                val numBands = eq.numberOfBands.toInt()
                for (b in 0 until numBands) {
                    val savedLevel = prefs.getInt("$KEY_BAND_PREFIX$b", Int.MIN_VALUE)
                    if (savedLevel != Int.MIN_VALUE) {
                        val range = eq.bandLevelRange
                        val clamped = savedLevel.coerceIn(range[0].toInt(), range[1].toInt())
                        eq.setBandLevel(b.toShort(), clamped.toShort())
                    }
                }
            }

            eq.enabled = eqEnabledPref
            bands = readBands(eq)
        }

        var bassSupported = false
        runCatching {
            val bb = BassBoost(0, audioSessionId)
            bassBoost = bb
            bassSupported = bb.strengthSupported
            if (bassSupported) {
                bb.setStrength(bassStrengthPref.toShort())
            }
            bb.enabled = bassEnabledPref
        }

        _state.update {
            it.copy(
                eqSupported = eqSupported,
                eqEnabled = eqEnabledPref && eqSupported,
                presets = presets,
                selectedPresetIndex = activePreset,
                bands = bands,
                bassBoostSupported = bassSupported,
                bassBoostEnabled = bassEnabledPref && bassSupported,
                bassBoostStrength = bassStrengthPref
            )
        }
    }

    private fun readBands(eq: Equalizer): List<EqBandInfo> {
        val range = eq.bandLevelRange
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()
        val count = eq.numberOfBands.toInt()
        return (0 until count).map { idx ->
            val shortIdx = idx.toShort()
            EqBandInfo(
                index = idx,
                centerFreqHz = eq.getCenterFreq(shortIdx) / 1000,
                minLevelMb = minMb,
                maxLevelMb = maxMb,
                currentLevelMb = eq.getBandLevel(shortIdx).toInt()
            )
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
        runCatching { equalizer?.enabled = enabled }
        _state.update { it.copy(eqEnabled = enabled) }
    }

    fun selectPreset(index: Int) {
        val eq = equalizer ?: return
        runCatching {
            eq.usePreset(index.toShort())
            prefs.edit().putInt(KEY_EQ_PRESET, index).apply()
            val updatedBands = readBands(eq)
            _state.update {
                it.copy(
                    selectedPresetIndex = index,
                    bands = updatedBands
                )
            }
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val clamped = levelMb.coerceIn(range[0].toInt(), range[1].toInt())
            eq.setBandLevel(bandIndex.toShort(), clamped.toShort())
            prefs.edit()
                .putInt(KEY_EQ_PRESET, -1)
                .putInt("$KEY_BAND_PREFIX$bandIndex", clamped)
                .apply()
            val updatedBands = readBands(eq)
            _state.update {
                it.copy(
                    selectedPresetIndex = -1,
                    bands = updatedBands
                )
            }
        }
    }

    fun resetEqualizer() {
        val eq = equalizer ?: return
        runCatching {
            val numBands = eq.numberOfBands.toInt()
            val editor = prefs.edit().putInt(KEY_EQ_PRESET, -1)
            for (b in 0 until numBands) {
                eq.setBandLevel(b.toShort(), 0)
                editor.putInt("$KEY_BAND_PREFIX$b", 0)
            }
            editor.apply()
            _state.update {
                it.copy(
                    selectedPresetIndex = -1,
                    bands = readBands(eq)
                )
            }
        }
    }

    fun setBassBoostEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BASS_ENABLED, enabled).apply()
        runCatching { bassBoost?.enabled = enabled }
        _state.update { it.copy(bassBoostEnabled = enabled) }
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        prefs.edit().putInt(KEY_BASS_STRENGTH, clamped).apply()
        runCatching {
            bassBoost?.let {
                if (it.strengthSupported) it.setStrength(clamped.toShort())
            }
        }
        _state.update { it.copy(bassBoostStrength = clamped) }
    }

    fun refreshOutputDevices() {
        val raw = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val filtered = raw
            .filter { isUserSelectableOutput(it.type) }
            .distinctBy { "${it.type}_${it.productName}" }
            .map { info ->
                AudioOutputDeviceUi(
                    id = info.id,
                    name = info.productName?.toString()?.takeIf { it.isNotBlank() }
                        ?: defaultDeviceName(info.type),
                    typeLabel = defaultDeviceTypeLabel(info.type),
                    deviceInfo = info
                )
            }
        _state.update { it.copy(outputDevices = filtered) }
    }

    fun selectOutputDevice(deviceId: Int?) {
        _state.update { it.copy(selectedOutputDeviceId = deviceId) }
        applySelectedOutputDevice()
    }

    private fun applySelectedOutputDevice() {
        val exo = player ?: return
        val selectedId = _state.value.selectedOutputDeviceId
        val deviceInfo = if (selectedId != null) {
            _state.value.outputDevices.find { it.id == selectedId }?.deviceInfo
        } else null
        exo.setPreferredAudioDevice(deviceInfo)
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

    private fun isUserSelectableOutput(type: Int): Boolean {
        return when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_LINE_ANALOG -> true
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                } else false
            }
        }
    }

    private fun defaultDeviceName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Altavoz del teléfono"
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Auriculares con cable"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Dispositivo Bluetooth"
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET -> "Audio USB"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Salida de línea"
        else -> "Salida de audio"
    }

    private fun defaultDeviceTypeLabel(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Altavoz"
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Cable"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        else -> "Dispositivo"
    }

    companion object {
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_BAND_PREFIX = "eq_band_"
        private const val KEY_BASS_ENABLED = "bass_enabled"
        private const val KEY_BASS_STRENGTH = "bass_strength"
    }
}
