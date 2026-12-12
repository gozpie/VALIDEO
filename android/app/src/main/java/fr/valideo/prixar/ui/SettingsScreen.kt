package fr.valideo.prixar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import fr.valideo.prixar.R
import fr.valideo.prixar.core.ClaudeModel
import fr.valideo.prixar.settings.AppSettings

/** Réglages : mode démo, clé API Claude, modèle et fréquence d'analyse. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSave: (AppSettings) -> Unit,
    onCancel: () -> Unit,
) {
    var demoMode by rememberSaveable { mutableStateOf(settings.demoMode) }
    var apiKey by rememberSaveable { mutableStateOf(settings.apiKey) }
    var model by rememberSaveable { mutableStateOf(settings.model) }
    var interval by rememberSaveable { mutableStateOf(settings.intervalSeconds) }
    val keyMissing = !demoMode && apiKey.isBlank()

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.mode_demo), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.mode_demo_help), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = demoMode, onCheckedChange = { demoMode = it })
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                enabled = !demoMode,
                label = { Text(stringResource(R.string.api_key)) },
                supportingText = { Text(stringResource(R.string.api_key_help)) },
                isError = keyMissing,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.model), style = MaterialTheme.typography.titleMedium)
            ClaudeModel.entries.forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = model == option, enabled = !demoMode, onClick = { model = option }),
                ) {
                    RadioButton(selected = model == option, onClick = null, enabled = !demoMode)
                    Text(option.label, modifier = Modifier.padding(start = 8.dp))
                }
            }

            Text(stringResource(R.string.interval), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppSettings.INTERVAL_CHOICES.forEach { seconds ->
                    FilterChip(
                        selected = interval == seconds,
                        onClick = { interval = seconds },
                        label = { Text(stringResource(R.string.seconds, seconds)) },
                    )
                }
            }
            Text(stringResource(R.string.cost_help), style = MaterialTheme.typography.bodySmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = {
                        onSave(AppSettings(apiKey.trim(), model, demoMode, interval))
                    },
                    enabled = !keyMissing,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}
