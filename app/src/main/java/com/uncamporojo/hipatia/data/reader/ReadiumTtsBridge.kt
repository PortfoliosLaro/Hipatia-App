package com.uncamporojo.hipatia.data.reader

import android.app.Application
import android.graphics.Color as AndroidColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.readium.navigator.media.common.MediaNavigator
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.navigator.media.tts.TtsNavigatorFactory
import org.readium.navigator.media.tts.android.AndroidTtsEngine
import org.readium.navigator.media.tts.android.AndroidTtsPreferences
import org.readium.navigator.media.tts.android.AndroidTtsSettings
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.Navigator
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication

/**
 * Estado observable del motor de lectura en voz alta (TTS) de Readium.
 */
data class TtsUiState(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val isReady: Boolean = false,
    val speed: Float = 1.0f,
    val errorMessage: String? = null,
    val activeUtteranceLocator: Locator? = null
)

/**
 * Puente entre `AndroidTtsNavigatorFactory` / `TtsNavigator` de Readium 3.4.0 y el lector visual.
 *
 * Resalta automáticamente la frase hablada en [DecorableNavigator] bajo el grupo `"tts"`
 * y navega cuando el TTS avanza a otra página o recurso.
 */
@OptIn(ExperimentalReadiumApi::class)
class ReadiumTtsBridge(
    private val application: Application,
    private val highlightTint: Int = AndroidColor.argb(96, 246, 213, 92)
) : TtsNavigator.Listener {

    companion object {
        const val DECORATION_GROUP_TTS = "tts"
        private const val DECORATION_ID_UTTERANCE = "tts-active-utterance"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(TtsUiState())
    val uiState: StateFlow<TtsUiState> = _uiState.asStateFlow()

    private var ttsNavigator: TtsNavigator<AndroidTtsSettings, AndroidTtsPreferences, AndroidTtsEngine.Error, AndroidTtsEngine.Voice>? = null
    private var visualNavigator: Navigator? = null
    private var observationJob: Job? = null

    /**
     * Inicia una sesión TTS para [publication] a partir de [startLocator] y la vincula con [navigator].
     */
    suspend fun start(
        publication: Publication,
        startLocator: Locator?,
        navigator: Navigator?
    ) {
        stopInternal(clearError = true)
        visualNavigator = navigator

        val factory = TtsNavigatorFactory(
            application = application,
            publication = publication
        )

        if (factory == null) {
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isPaused = false,
                    isReady = false,
                    errorMessage = "Esta publicación no es compatible con lectura en voz alta."
                )
            }
            return
        }

        val currentSpeed = _uiState.value.speed.toDouble().coerceIn(0.5, 3.0)
        val initialPreferences = AndroidTtsPreferences(speed = currentSpeed)

        val created = factory.createNavigator(
            listener = this,
            initialLocator = startLocator,
            initialPreferences = initialPreferences
        )

        created.fold(
            onSuccess = { tts ->
                ttsNavigator = tts
                observeTts(tts)
                _uiState.update {
                    it.copy(
                        isReady = true,
                        errorMessage = null
                    )
                }
                tts.play()
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isPaused = false,
                        isReady = false,
                        errorMessage = "No se pudo inicializar el motor TTS: $error"
                    )
                }
            }
        )
    }

    /**
     * Actualiza la referencia al [Navigator] visual activo (p. ej. tras recreación de fragmento).
     */
    fun attachNavigator(navigator: Navigator?) {
        visualNavigator = navigator
        val currentLocator = _uiState.value.activeUtteranceLocator
        if (currentLocator != null) {
            scope.launch {
                applyUtteranceHighlight(currentLocator)
            }
        }
    }

    fun pause() {
        ttsNavigator?.pause()
    }

    fun resume() {
        ttsNavigator?.play()
    }

    fun stop() {
        stopInternal(clearError = true)
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _uiState.update { it.copy(speed = clamped) }
        ttsNavigator?.submitPreferences(AndroidTtsPreferences(speed = clamped.toDouble()))
    }

    fun nextSentence() {
        val tts = ttsNavigator ?: return
        if (tts.hasNextUtterance()) {
            tts.skipToNextUtterance()
        }
    }

    fun previousSentence() {
        val tts = ttsNavigator ?: return
        if (tts.hasPreviousUtterance()) {
            tts.skipToPreviousUtterance()
        }
    }

    fun close() {
        stopInternal(clearError = true)
        scope.cancel()
    }

    override fun onStopRequested() {
        scope.launch {
            stopInternal(clearError = false)
        }
    }

    private fun observeTts(
        tts: TtsNavigator<AndroidTtsSettings, AndroidTtsPreferences, AndroidTtsEngine.Error, AndroidTtsEngine.Voice>
    ) {
        observationJob?.cancel()
        observationJob = scope.launch {
            launch {
                tts.playback.collectLatest { playback ->
                    val state = playback.state
                    val failureMessage = (state as? TtsNavigator.State.Failure)?.error?.toString()
                    val isEnded = state is MediaNavigator.State.Ended
                    val isReady = state is MediaNavigator.State.Ready
                    val playWhenReady = playback.playWhenReady

                    _uiState.update { current ->
                        current.copy(
                            isReady = isReady,
                            isPlaying = isReady && playWhenReady,
                            isPaused = isReady && !playWhenReady,
                            errorMessage = failureMessage ?: current.errorMessage
                        )
                    }

                    if (isEnded) {
                        clearHighlight()
                    }
                }
            }

            launch {
                tts.location.collectLatest { location ->
                    val utteranceLocator = location.utteranceLocator
                    _uiState.update { it.copy(activeUtteranceLocator = utteranceLocator) }
                    syncVisualNavigator(utteranceLocator)
                    applyUtteranceHighlight(utteranceLocator)
                }
            }
        }
    }

    private fun syncVisualNavigator(utteranceLocator: Locator) {
        val nav = visualNavigator ?: return
        val currentVisual = nav.currentLocator.value
        val sameHref = currentVisual.href == utteranceLocator.href
        val currentProgression = currentVisual.locations.progression
        val utteranceProgression = utteranceLocator.locations.progression

        if (!sameHref ||
            (currentProgression != null && utteranceProgression != null &&
                kotlin.math.abs(currentProgression - utteranceProgression) > 0.001)
        ) {
            nav.go(utteranceLocator, animated = true)
        }
    }

    private suspend fun applyUtteranceHighlight(locator: Locator) {
        val decorable = visualNavigator as? DecorableNavigator ?: return
        val decoration = Decoration(
            id = DECORATION_ID_UTTERANCE,
            locator = locator,
            style = Decoration.Style.Highlight(tint = highlightTint)
        )
        decorable.applyDecorations(listOf(decoration), DECORATION_GROUP_TTS)
    }

    private suspend fun clearHighlight() {
        val decorable = visualNavigator as? DecorableNavigator ?: return
        decorable.applyDecorations(emptyList(), DECORATION_GROUP_TTS)
    }

    private fun stopInternal(clearError: Boolean) {
        observationJob?.cancel()
        observationJob = null
        ttsNavigator?.close()
        ttsNavigator = null

        val decorable = visualNavigator as? DecorableNavigator
        if (decorable != null) {
            scope.launch {
                decorable.applyDecorations(emptyList(), DECORATION_GROUP_TTS)
            }
        }
        visualNavigator = null

        _uiState.update { current ->
            current.copy(
                isPlaying = false,
                isPaused = false,
                isReady = false,
                activeUtteranceLocator = null,
                errorMessage = if (clearError) null else current.errorMessage
            )
        }
    }
}
