package com.collection.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.collection.app.AppViewModel

@Composable
fun SetupScreen(vm: AppViewModel) {
    var name by rememberSaveable { mutableStateOf(vm.userName) }
    var code by rememberSaveable { mutableStateOf("") }
    val nameOk = name.trim().length >= 2

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text("Collection", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
            Text(
                "Pièces de 2 € et livres, à remplir à plusieurs. Ce que l'un coche apparaît chez tous les autres.",
                style = MaterialTheme.typography.bodyLarge,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Ton prénom et nom") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider()

            Text("Rejoindre une collection", style = MaterialTheme.typography.titleMedium)
            Text("Entre le code que t'a envoyé un membre du groupe.", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6) },
                label = { Text("Code (6 caractères)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.joinCollection(name, code) },
                enabled = nameOk && code.length == 6 && !vm.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Rejoindre") }

            HorizontalDivider()

            Text("Ou créer la collection", style = MaterialTheme.typography.titleMedium)
            Text(
                "À faire une seule fois, par une seule personne. Elle démarre avec ce qui était déjà coché dans le fichier Excel.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = { vm.createCollection(name) },
                enabled = nameOk && !vm.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Créer une nouvelle collection") }

            if (vm.busy) {
                CircularProgressIndicator(Modifier.size(32.dp).align(Alignment.CenterHorizontally))
            }
            vm.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Start)
            }
            if (!nameOk) {
                Text(
                    "Commence par écrire ton prénom et nom : il s'affiche à côté de ce que tu ajoutes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
