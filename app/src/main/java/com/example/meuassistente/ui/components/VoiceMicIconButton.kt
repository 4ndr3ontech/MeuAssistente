package com.example.meuassistente.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.util.Locale

private fun buildSpeechIntent(prompt: String): Intent {
    val ptBrTag = Locale("pt", "BR").toLanguageTag()
    return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        )
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, ptBrTag)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, ptBrTag)
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    }
}

private fun tryLaunchSpeech(
    context: Context,
    launcher: ActivityResultLauncher<Intent>,
    prompt: String
) {
    try {
        launcher.launch(buildSpeechIntent(prompt))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(
            context,
            "Reconhecimento de voz não disponível neste aparelho.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
fun VoiceMicIconButton(
    currentText: String,
    onAppendOrSetText: (String) -> Unit,
    modifier: Modifier = Modifier,
    prompt: String = "Fale agora..."
) {
    val context = LocalContext.current

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull { !it.isNullOrBlank() }
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                val merged = if (currentText.isBlank()) {
                    spoken
                } else {
                    "${currentText.trimEnd()} $spoken"
                }
                onAppendOrSetText(merged)
            } else {
                Toast.makeText(
                    context,
                    "Nenhuma fala detectada. Tente falar novamente.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            val errorCode = result.data?.getIntExtra(RecognizerIntent.EXTRA_CONFIDENCE_SCORES.toString(), -1) ?: -1
            if (errorCode != -1) {
                Toast.makeText(
                    context,
                    "Falha na captura de voz. Verifique o microfone e o serviço de voz.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            tryLaunchSpeech(context, speechLauncher, prompt)
        } else {
            Toast.makeText(
                context,
                "Permissão de microfone negada para ditado por voz.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    IconButton(
        onClick = {
            val hasMicPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMicPermission) {
                tryLaunchSpeech(context, speechLauncher, prompt)
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "Digitar por voz",
            tint = MaterialTheme.colorScheme.primary
        )
    }
}
