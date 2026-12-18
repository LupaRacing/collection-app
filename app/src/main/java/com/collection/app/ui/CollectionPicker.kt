package com.collection.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp

/** Collections françaises des romans d'Agatha Christie proposées dans la fiche d'un livre. */
val AGATHA_COLLECTIONS = listOf(
    "Le Masque",
    "Le Club des Masques",
    "Le Livre de Poche",
    "Les Intégrales du Masque",
    "Hachette Collections",
    "Éditions Rencontre",
    "France Loisirs",
)

private const val OTHER = "Autre…"

/**
 * Choix de la collection d'un livre dans une liste ; « Autre… » ouvre une case pour écrire
 * le nom. [value] contient directement le nom retenu (collection de la liste ou texte libre).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionPicker(value: MutableState<String>, label: String) {
    var expanded by remember { mutableStateOf(false) }
    var otherMode by remember { mutableStateOf(value.value.isNotBlank() && value.value !in AGATHA_COLLECTIONS) }
    val shown = when {
        otherMode -> OTHER
        value.value.isBlank() -> ""
        else -> value.value
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
            OutlinedTextField(
                value = shown,
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                placeholder = { Text("Choisir…", fontStyle = FontStyle.Italic) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                singleLine = true,
                colors = libraryFieldColors(),
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = lib.card,
            ) {
                (AGATHA_COLLECTIONS + OTHER).forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option, color = if (option == shown) lib.gold else lib.ink) },
                        onClick = {
                            if (option == OTHER) {
                                if (!otherMode) value.value = ""
                                otherMode = true
                            } else {
                                otherMode = false
                                value.value = option
                            }
                            expanded = false
                        },
                    )
                }
                if (shown.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Effacer", color = lib.inkSoft, fontStyle = FontStyle.Italic) },
                        onClick = {
                            otherMode = false
                            value.value = ""
                            expanded = false
                        },
                    )
                }
            }
        }
        if (otherMode) {
            OutlinedTextField(
                value = value.value,
                onValueChange = { value.value = it },
                label = { Text("Nom de la collection") },
                singleLine = true,
                colors = libraryFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Choix d'une année dans une liste, de [fromYear] (en haut) à l'année en cours (en bas).
 * [value] contient l'année choisie sous forme de texte, ou vide.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearPicker(value: MutableState<String>, label: String, fromYear: Int) {
    var expanded by remember { mutableStateOf(false) }
    val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    val years = remember(fromYear, currentYear) { (minOf(fromYear, currentYear)..currentYear).map { it.toString() } }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value.value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text("Choisir…", fontStyle = FontStyle.Italic) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            colors = libraryFieldColors(),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = lib.card,
        ) {
            if (value.value.isNotEmpty()) {
                DropdownMenuItem(
                    text = { Text("Effacer", color = lib.inkSoft, fontStyle = FontStyle.Italic) },
                    onClick = { value.value = ""; expanded = false },
                )
            }
            years.forEach { y ->
                DropdownMenuItem(
                    text = { Text(y, color = if (y == value.value) lib.gold else lib.ink) },
                    onClick = { value.value = y; expanded = false },
                )
            }
        }
    }
}
