package com.collection.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.collection.app.data.Updater
import kotlinx.coroutines.launch

/** Propose, à l'ouverture, d'installer la nouvelle version publiée sur GitHub (rien si à jour). */
@Composable
fun UpdateDialog() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) } // null : pas de téléchargement en cours
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { release = Updater.findUpdate(context) }
    val r = release ?: return
    val busy = progress != null

    AlertDialog(
        onDismissRequest = { if (!busy) release = null },
        containerColor = lib.card,
        titleContentColor = lib.ink,
        textContentColor = lib.ink,
        title = { Text("Mise à jour disponible") },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("La version ${r.name} de Collection est prête à être installée.")
                if (r.notes.isNotBlank()) {
                    Text(r.notes, style = MaterialTheme.typography.bodyMedium, color = lib.inkSoft)
                }
                progress?.let { p ->
                    LinearProgressIndicator(progress = { p }, color = lib.accent, modifier = Modifier.fillMaxWidth())
                }
                if (failed) Text("Le téléchargement a échoué. Vérifiez la connexion et réessayez.", color = lib.accent)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = lib.accent),
                onClick = {
                    failed = false
                    progress = 0f
                    scope.launch {
                        runCatching { Updater.install(context, Updater.download(context, r) { progress = it }) }
                            .onFailure { failed = true }
                        progress = null
                    }
                },
            ) { Text(if (failed) "Réessayer" else "Mettre à jour") }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = lib.inkSoft),
                onClick = { release = null },
            ) { Text("Plus tard") }
        },
    )
}
