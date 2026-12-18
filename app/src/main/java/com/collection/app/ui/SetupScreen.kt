package com.collection.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.collection.app.AppViewModel
import com.collection.app.R

@Composable
fun SetupScreen(vm: AppViewModel) {
    var name by rememberSaveable { mutableStateOf(vm.userName) }
    var code by rememberSaveable { mutableStateOf("") }
    val nameOk = name.trim().length >= 2
    val l = lib
    val parchment = Color(0xFFF6EBD0)

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(l.leather, l.leatherDark, Color(0xFF1E0B08)))),
    ) {
        Column(
            Modifier
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(20.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.size(112.dp))
                Spacer(Modifier.height(16.dp))
                Text("EX-LIBRIS", fontFamily = Lora, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 4.sp, color = l.goldBright)
                Text("Collection", style = MaterialTheme.typography.displaySmall, color = parchment)
                Spacer(Modifier.height(8.dp))
                Ornament(color = l.goldBright, width = 200.dp)
                Spacer(Modifier.height(10.dp))
                Text(
                    "Pièces de 2 € et livres anciens, réunis à plusieurs.\nCe que l'un ajoute apparaît chez tous les autres.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = parchment.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
            }

            LibraryCard {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Votre prénom et nom") },
                        singleLine = true,
                        colors = libraryFieldColors(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!nameOk) {
                        Text(
                            "Il figurera dans le registre, à côté de chaque ajout.",
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = l.inkSoft,
                        )
                    }

                    Rule("Rejoindre une collection")
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6) },
                        label = { Text("Code à 6 caractères") },
                        singleLine = true,
                        colors = libraryFieldColors(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { vm.joinCollection(name, code) },
                        enabled = nameOk && code.length == 6 && !vm.busy,
                        colors = ButtonDefaults.buttonColors(containerColor = l.leather, contentColor = l.goldBright),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Rejoindre", fontSize = 16.sp) }

                    Rule("ou")
                    OutlinedButton(
                        onClick = { vm.createCollection(name) },
                        enabled = nameOk && !vm.busy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = l.leather),
                        border = androidx.compose.foundation.BorderStroke(1.dp, l.gold),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Créer une nouvelle collection") }
                    Text(
                        "À faire une seule fois, par une seule personne : elle démarre avec ce qui était coché dans le fichier Excel.",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = l.inkSoft,
                    )

                    if (vm.busy) {
                        CircularProgressIndicator(Modifier.size(32.dp).align(Alignment.CenterHorizontally), color = l.gold)
                    }
                    vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

/** Filet horizontal avec un intitulé centré. */
@Composable
private fun Rule(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = lib.rule)
        Text(
            text,
            style = MaterialTheme.typography.titleSmall.copy(fontStyle = FontStyle.Italic),
            color = lib.gold,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        HorizontalDivider(Modifier.weight(1f), color = lib.rule)
    }
}
