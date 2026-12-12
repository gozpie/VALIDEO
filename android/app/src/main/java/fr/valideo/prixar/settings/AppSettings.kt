package fr.valideo.prixar.settings

import android.content.Context
import android.content.SharedPreferences
import fr.valideo.prixar.core.ClaudeModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Réglages de l'application. */
data class AppSettings(
    val apiKey: String = "",
    val model: ClaudeModel = ClaudeModel.OPUS,
    val demoMode: Boolean = true,
    val intervalSeconds: Int = DEFAULT_INTERVAL_SECONDS,
) {
    /** Vrai si l'application peut analyser : mode démo ou clé API renseignée. */
    val canAnalyze: Boolean get() = demoMode || apiKey.isNotBlank()

    companion object {
        const val DEFAULT_INTERVAL_SECONDS = 3
        val INTERVAL_CHOICES = listOf(2, 3, 5, 10)
    }
}

/**
 * Stocke les réglages dans les préférences privées de l'application.
 *
 * La clé API reste sur le téléphone, dans le stockage privé de l'application
 * (non sauvegardé : `allowBackup="false"`). Elle n'est envoyée qu'à l'API Claude.
 */
class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("prixar_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putString(KEY_API_KEY, updated.apiKey.trim())
            .putString(KEY_MODEL, updated.model.name)
            .putBoolean(KEY_DEMO, updated.demoMode)
            .putInt(KEY_INTERVAL, updated.intervalSeconds)
            .apply()
        _settings.value = updated.copy(apiKey = updated.apiKey.trim())
    }

    private fun load(): AppSettings = AppSettings(
        apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
        model = prefs.getString(KEY_MODEL, null)
            ?.let { name -> ClaudeModel.entries.firstOrNull { it.name == name } }
            ?: ClaudeModel.OPUS,
        demoMode = prefs.getBoolean(KEY_DEMO, true),
        intervalSeconds = prefs.getInt(KEY_INTERVAL, AppSettings.DEFAULT_INTERVAL_SECONDS),
    )

    private companion object {
        const val KEY_API_KEY = "api_key"
        const val KEY_MODEL = "model"
        const val KEY_DEMO = "demo_mode"
        const val KEY_INTERVAL = "interval_seconds"
    }
}
