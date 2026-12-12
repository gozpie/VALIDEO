package fr.valideo.prixar.analysis

import android.app.Application
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.valideo.prixar.camera.FrameConverter
import fr.valideo.prixar.core.AnalysisException
import fr.valideo.prixar.core.ClaudePriceAnalyzer
import fr.valideo.prixar.core.DemoPriceAnalyzer
import fr.valideo.prixar.core.DetectedObject
import fr.valideo.prixar.core.PriceAnalyzer
import fr.valideo.prixar.settings.AppSettings
import fr.valideo.prixar.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** État affiché par l'écran caméra. */
data class PriceUiState(
    val objects: List<DetectedObject> = emptyList(),
    /** Dimensions de l'image analysée, pour replacer les rectangles sur l'aperçu. */
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val analyzing: Boolean = false,
    val paused: Boolean = false,
    val error: String? = null,
)

/**
 * Reçoit les images de la caméra, en envoie une à l'analyse à intervalle régulier
 * (jamais deux à la fois) et publie les objets reconnus.
 */
class PriceViewModel(application: Application) : AndroidViewModel(application) {

    val settingsRepository = SettingsRepository(application)
    val settings: StateFlow<AppSettings> = settingsRepository.settings

    private val _state = MutableStateFlow(PriceUiState())
    val state: StateFlow<PriceUiState> = _state.asStateFlow()

    private val busy = AtomicBoolean(false)

    @Volatile
    private var lastStartMillis = 0L

    /** Délai supplémentaire après une erreur de quota, remis à zéro au premier succès. */
    @Volatile
    private var backoffMillis = 0L

    private var analyzer: PriceAnalyzer = DemoPriceAnalyzer()
    private var analyzerSettings: AppSettings? = null

    fun togglePause() {
        _state.update { it.copy(paused = !it.paused, error = null) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsRepository.update(transform)
        // Les anciens résultats ne correspondent plus forcément au nouveau mode.
        _state.update { it.copy(objects = emptyList(), error = null) }
        backoffMillis = 0L
    }

    /** Appelé par CameraX sur son exécuteur d'analyse, pour chaque image. */
    fun onFrame(image: ImageProxy) {
        val current = settings.value
        val now = System.currentTimeMillis()
        val dueAt = lastStartMillis + current.intervalSeconds * 1_000L + backoffMillis
        if (_state.value.paused || !current.canAnalyze || now < dueAt || !busy.compareAndSet(false, true)) {
            image.close()
            return
        }
        lastStartMillis = now

        val frame = try {
            FrameConverter.convert(image)
        } catch (e: RuntimeException) {
            busy.set(false)
            _state.update { it.copy(error = "Image de la caméra illisible.") }
            return
        } finally {
            image.close()
        }

        _state.update { it.copy(analyzing = true) }
        viewModelScope.launch {
            try {
                val objects = withContext(Dispatchers.IO) { analyzerFor(current).analyze(frame) }
                backoffMillis = 0L
                _state.update {
                    it.copy(
                        objects = objects,
                        frameWidth = frame.width,
                        frameHeight = frame.height,
                        error = null,
                    )
                }
            } catch (e: AnalysisException) {
                handleError(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Filet de sécurité : une erreur imprévue ne doit pas fermer l'application.
                _state.update { it.copy(error = "Erreur inattendue pendant l'analyse.") }
            } finally {
                busy.set(false)
                _state.update { it.copy(analyzing = false) }
            }
        }
    }

    private fun handleError(e: AnalysisException) {
        when (e.kind) {
            AnalysisException.Kind.AUTHENTICATION ->
                // Inutile de réessayer avec une clé refusée : on met en pause.
                _state.update { it.copy(paused = true, error = "${e.message} Vérifiez la clé dans les réglages.") }
            AnalysisException.Kind.RATE_LIMITED -> {
                backoffMillis = (backoffMillis * 2).coerceIn(MIN_BACKOFF_MILLIS, MAX_BACKOFF_MILLIS)
                _state.update { it.copy(error = e.message) }
            }
            else -> _state.update { it.copy(error = e.message) }
        }
    }

    /** Recrée l'analyseur seulement quand les réglages qui le concernent changent. */
    private fun analyzerFor(current: AppSettings): PriceAnalyzer {
        val previous = analyzerSettings
        val unchanged = previous != null && previous.demoMode == current.demoMode &&
            previous.apiKey == current.apiKey && previous.model == current.model
        if (!unchanged) {
            (analyzer as? AutoCloseable)?.close()
            analyzer = if (current.demoMode) DemoPriceAnalyzer() else ClaudePriceAnalyzer(current.apiKey, current.model)
            analyzerSettings = current
        }
        return analyzer
    }

    override fun onCleared() {
        (analyzer as? AutoCloseable)?.close()
    }

    private companion object {
        const val MIN_BACKOFF_MILLIS = 5_000L
        const val MAX_BACKOFF_MILLIS = 60_000L
    }
}
