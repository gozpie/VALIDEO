package fr.valideo.prixar.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.valideo.prixar.R
import fr.valideo.prixar.analysis.PriceUiState
import fr.valideo.prixar.analysis.PriceViewModel
import fr.valideo.prixar.settings.AppSettings

/**
 * Écran principal : demande la permission caméra, puis affiche l'aperçu caméra,
 * les étiquettes de prix et la barre d'état. Ouvre les réglages à la demande.
 */
@Composable
fun CameraScreen(viewModel: PriceViewModel = viewModel()) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    // Demande automatique au premier lancement.
    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // Au premier lancement sans clé ni mode démo, on ouvre directement les réglages.
    var showSettings by rememberSaveable { mutableStateOf(!settings.canAnalyze) }

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(
            settings = settings,
            onSave = { updated ->
                viewModel.updateSettings { updated }
                showSettings = false
            },
            onCancel = { showSettings = false },
        )
        return
    }

    if (!hasPermission) {
        PermissionRequest(onRequest = { launcher.launch(Manifest.permission.CAMERA) })
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CameraPreview(onFrame = viewModel::onFrame, modifier = Modifier.fillMaxSize())
        PriceOverlay(
            objects = state.objects,
            frameWidth = state.frameWidth,
            frameHeight = state.frameHeight,
        )
        StatusBar(
            state = state,
            settings = settings,
            onTogglePause = viewModel::togglePause,
            onOpenSettings = { showSettings = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(12.dp),
        )
    }
}

@Composable
private fun StatusBar(
    state: PriceUiState,
    settings: AppSettings,
    onTogglePause: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.analyzing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(modifier = Modifier.padding(4.dp))
            }
            Text(
                text = statusText(state, settings),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
        }
        state.error?.let { error ->
            Text(text = error, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 4.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = onTogglePause, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (state.paused) R.string.resume else R.string.pause))
            }
            FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.settings))
            }
        }
    }
}

@Composable
private fun statusText(state: PriceUiState, settings: AppSettings): String = when {
    state.paused -> stringResource(R.string.status_paused)
    !settings.canAnalyze -> stringResource(R.string.status_no_key)
    else -> {
        val mode = if (settings.demoMode) stringResource(R.string.mode_demo) else settings.model.label
        val count = state.objects.size
        stringResource(R.string.status_running, mode, count)
    }
}

@Composable
private fun PermissionRequest(onRequest: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.permission_rationale),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onRequest) {
            Text(stringResource(R.string.permission_button))
        }
    }
}
