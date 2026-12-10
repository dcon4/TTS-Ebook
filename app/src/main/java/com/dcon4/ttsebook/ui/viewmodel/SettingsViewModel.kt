package com.dcon4.ttsebook.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dcon4.ttsebook.BuildConfig
import com.dcon4.ttsebook.debug.DebugLogger
import com.dcon4.ttsebook.playback.TtsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    application: Application,
    private val ttsManager: TtsManager
) : AndroidViewModel(application) {

    companion object {
        private const val PREFS_NAME = "ttsebook_settings"
        private const val KEY_VERBOSE_LOGGING = "verbose_logging"
        private const val KEY_MEDIA_SESSION_ENABLED = "media_session_enabled"
        private const val KEY_SHOW_PDF_PAGES = "show_pdf_pages"
        private const val KEY_SHOW_EMBEDDED_IMAGES = "show_embedded_images"
        private const val KEY_PAUSE_ON_VOLUME_ZERO = "pause_on_volume_zero"
        private const val KEY_SPLIT_LONG_SENTENCES = "split_long_sentences_enabled"
        private const val KEY_SPLIT_LONG_SENTENCE_WORDS = "split_long_sentence_words"
        const val DEFAULT_SPLIT_WORDS = 100
        const val MIN_SPLIT_WORDS = 10
        const val MAX_SPLIT_WORDS = 500
    }

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _engines = MutableStateFlow<List<TextToSpeech.EngineInfo>>(emptyList())
    val engines: StateFlow<List<TextToSpeech.EngineInfo>> = _engines.asStateFlow()

    private val _voices = MutableStateFlow<List<Voice>>(emptyList())
    val voices: StateFlow<List<Voice>> = _voices.asStateFlow()

    private val _selectedEngine = MutableStateFlow<String?>(null)
    val selectedEngine: StateFlow<String?> = _selectedEngine.asStateFlow()

    private val _selectedVoice = MutableStateFlow<String?>(null)
    val selectedVoice: StateFlow<String?> = _selectedVoice.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _verboseEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_VERBOSE_LOGGING, true)
    )
    val verboseEnabled: StateFlow<Boolean> = _verboseEnabled.asStateFlow()

    private val _mediaSessionEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_MEDIA_SESSION_ENABLED, true)
    )
    val mediaSessionEnabled: StateFlow<Boolean> = _mediaSessionEnabled.asStateFlow()

    private val _showPdfPages = MutableStateFlow(
        prefs.getBoolean(KEY_SHOW_PDF_PAGES, true)
    )
    val showPdfPages: StateFlow<Boolean> = _showPdfPages.asStateFlow()

    private val _showEmbeddedImages = MutableStateFlow(
        prefs.getBoolean(KEY_SHOW_EMBEDDED_IMAGES, true)
    )
    val showEmbeddedImages: StateFlow<Boolean> = _showEmbeddedImages.asStateFlow()

    private val _pauseOnVolumeZero = MutableStateFlow(
        prefs.getBoolean(KEY_PAUSE_ON_VOLUME_ZERO, true)
    )
    val pauseOnVolumeZero: StateFlow<Boolean> = _pauseOnVolumeZero.asStateFlow()

    private val _splitLongSentences = MutableStateFlow(
        prefs.getBoolean(KEY_SPLIT_LONG_SENTENCES, false)
    )
    val splitLongSentences: StateFlow<Boolean> = _splitLongSentences.asStateFlow()

    private val _splitLongSentenceWords = MutableStateFlow(
        prefs.getInt(KEY_SPLIT_LONG_SENTENCE_WORDS, DEFAULT_SPLIT_WORDS)
            .coerceIn(MIN_SPLIT_WORDS, MAX_SPLIT_WORDS)
    )
    val splitLongSentenceWords: StateFlow<Int> = _splitLongSentenceWords.asStateFlow()

    init {
        loadTtsSettings()
    }

    private fun loadTtsSettings() {
        if (!ttsManager.ttsReady) {
            ttsManager.initTts { refreshVoices() }
        } else {
            refreshVoices()
        }
        _selectedEngine.value = ttsManager.enginePackage
        _selectedVoice.value = ttsManager.voiceName
        _speechRate.value = ttsManager.speechRate
    }

    fun refreshVoices() {
        _engines.value = ttsManager.getAvailableEngines()
        _voices.value = ttsManager.getAvailableVoices()
    }

    fun selectEngine(engine: String?) {
        _selectedEngine.value = engine
        ttsManager.reinitWithEngine(engine)
        viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            _voices.value = ttsManager.getAvailableVoices()
        }
    }

    fun selectVoice(voice: String?) {
        _selectedVoice.value = voice
        ttsManager.setVoice(voice)
    }

    fun setSpeechRate(rate: Float) {
        _speechRate.value = rate
        ttsManager.setSpeechRate(rate)
    }

    fun toggleMediaSessionEnabled() {
        val newValue = !_mediaSessionEnabled.value
        _mediaSessionEnabled.value = newValue
        prefs.edit().putBoolean(KEY_MEDIA_SESSION_ENABLED, newValue).apply()
        val intent = android.content.Intent(
            getApplication(),
            com.dcon4.ttsebook.playback.TtsPlaybackService::class.java
        ).setAction(com.dcon4.ttsebook.playback.TtsPlaybackService.ACTION_UPDATE_SETTINGS)
        getApplication<android.app.Application>().startService(intent)
        DebugLogger.verbose("SettingsViewModel", "Media session toggled to $newValue")
    }

    fun toggleVerboseLogging() {
        val newValue = !_verboseEnabled.value
        _verboseEnabled.value = newValue
        prefs.edit().putBoolean(KEY_VERBOSE_LOGGING, newValue).apply()
        DebugLogger.verboseEnabled = newValue
        DebugLogger.verbose("SettingsViewModel", "Verbose logging toggled to $newValue")
    }

    fun toggleShowPdfPages() {
        val newValue = !_showPdfPages.value
        _showPdfPages.value = newValue
        prefs.edit().putBoolean(KEY_SHOW_PDF_PAGES, newValue).apply()
        DebugLogger.verbose("SettingsViewModel", "Show PDF pages toggled to $newValue")
    }

    fun toggleShowEmbeddedImages() {
        val newValue = !_showEmbeddedImages.value
        _showEmbeddedImages.value = newValue
        prefs.edit().putBoolean(KEY_SHOW_EMBEDDED_IMAGES, newValue).apply()
        DebugLogger.verbose("SettingsViewModel", "Show embedded images toggled to $newValue")
    }

    fun togglePauseOnVolumeZero() {
        val newValue = !_pauseOnVolumeZero.value
        _pauseOnVolumeZero.value = newValue
        prefs.edit().putBoolean(KEY_PAUSE_ON_VOLUME_ZERO, newValue).apply()
        val intent = android.content.Intent(
            getApplication(),
            com.dcon4.ttsebook.playback.TtsPlaybackService::class.java
        ).setAction(com.dcon4.ttsebook.playback.TtsPlaybackService.ACTION_UPDATE_SETTINGS)
        getApplication<android.app.Application>().startService(intent)
        DebugLogger.verbose("SettingsViewModel", "Pause on volume zero toggled to $newValue")
    }

    fun toggleSplitLongSentences() {
        val newValue = !_splitLongSentences.value
        _splitLongSentences.value = newValue
        prefs.edit().putBoolean(KEY_SPLIT_LONG_SENTENCES, newValue).apply()
        notifySettingsChanged()
        DebugLogger.verbose("SettingsViewModel", "Split long sentences toggled to $newValue")
    }

    fun updateSplitLongSentenceWords(words: Int) {
        _splitLongSentenceWords.value = words.coerceIn(MIN_SPLIT_WORDS, MAX_SPLIT_WORDS)
    }

    fun saveSplitLongSentenceWords() {
        val value = _splitLongSentenceWords.value
        prefs.edit().putInt(KEY_SPLIT_LONG_SENTENCE_WORDS, value).apply()
        notifySettingsChanged()
        DebugLogger.verbose("SettingsViewModel", "Split long sentence words set to $value")
    }

    private fun notifySettingsChanged() {
        getApplication<Application>().startService(
            android.content.Intent(
                getApplication(),
                com.dcon4.ttsebook.playback.TtsPlaybackService::class.java
            ).setAction(com.dcon4.ttsebook.playback.TtsPlaybackService.ACTION_UPDATE_SETTINGS)
        )
    }

    fun getShareLogIntent(): Intent? {
        val file = DebugLogger.getLogFile()?.takeIf { it.exists() } ?: return null
        val uri = FileProvider.getUriForFile(
            getApplication(),
            "${BuildConfig.APPLICATION_ID}.debug.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun getEmailLogIntent(): Intent? {
        val file = DebugLogger.getLogFile()?.takeIf { it.exists() } ?: return null
        val uri = FileProvider.getUriForFile(
            getApplication(),
            "${BuildConfig.APPLICATION_ID}.debug.fileprovider",
            file
        )
        val dateTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        return Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_SUBJECT, "TTS Ebook debug log - $dateTime")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
