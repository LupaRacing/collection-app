package com.collection.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.collection.app.AppViewModel
import com.collection.app.data.Section
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDate(d: Date?): String =
    d?.let { SimpleDateFormat("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE).format(it) } ?: ""

fun percent(owned: Int, total: Int): String =
    if (total == 0) "0 %" else "${(owned * 100.0 / total).let { if (it > 0 && it < 1) "<1" else it.toInt().toString() }} %"

@Composable
fun ProgressRow(label: String, owned: Int, total: Int, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                "$owned / $total · ${percent(owned, total)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else owned.toFloat() / total },
            color = color,
            trackColor = color.copy(alpha = 0.18f),
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
            gapSize = 0.dp,
            modifier = Modifier.fillMaxWidth().height(8.dp),
        )
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Clear, "Effacer") }
        },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}

enum class OwnedFilter(val label: String) { ALL("Toutes"), OWNED("Possédées"), MISSING("Manquantes") }

@Composable
fun OwnedFilterChips(selected: OwnedFilter, onSelect: (OwnedFilter) -> Unit, labels: List<String>? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OwnedFilter.entries.forEachIndexed { i, f ->
            FilterChip(selected = selected == f, onClick = { onSelect(f) }, label = { Text(labels?.get(i) ?: f.label) })
        }
    }
}

/** Normalise une chaîne pour une recherche sans accents ni majuscules. */
fun String.searchKey(): String =
    java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "")
        .lowercase()

/** Fiche détaillée d'un élément : possédé, doubles, champs libres, qui l'a ajouté. */
@Composable
fun ItemDialog(vm: AppViewModel, section: Section, id: String, onDismiss: () -> Unit) {
    val state by vm.state.collectAsState()
    val item = state[section.key]?.get(id) ?: com.collection.app.data.ItemState()
    val catalog = vm.catalog

    val title: String
    val details = mutableListOf<String>()
    // Champs texte libres : (clé Firestore, libellé, clavier numérique ?)
    val textFields = mutableListOf<Triple<String, String, Boolean>>()
    when (section) {
        Section.COURANTES -> {
            title = catalog.label(section, id)
        }
        Section.COMMEMO -> {
            val c = catalog.commemo(id)
            title = c?.let { "${it.country} · ${it.year}" } ?: id
            c?.theme?.takeIf { it.isNotBlank() }?.let { details += it }
            c?.mintage?.let { details += "Tirage : ${"%,d".format(Locale.FRANCE, it)} exemplaires" }
            textFields += Triple("condition", "État", false)
            textFields += Triple("value", "Cote (€)", true)
        }
        Section.BECASSINE, Section.AGATHA -> {
            val b = catalog.book(id)
            title = b?.title ?: id
            b?.let {
                details += listOfNotNull(
                    it.num?.let { n -> "N° $n" },
                    it.year?.toString(),
                    it.type.takeIf { t -> t.isNotBlank() },
                ).joinToString(" · ")
                if (it.hero.isNotBlank()) details += "Héros : ${it.hero}"
            }
            textFields += Triple("note", if (section == Section.BECASSINE) "Année de la BD" else "Collection du livre", false)
        }
    }

    val edits = remember(id) {
        textFields.associate { (key, _, _) ->
            key to mutableStateOf(
                when (key) {
                    "condition" -> item.condition
                    "value" -> item.value
                    else -> item.note
                },
            )
        }
    }

    fun saveAndClose() {
        edits.forEach { (key, s) ->
            val old = when (key) {
                "condition" -> item.condition
                "value" -> item.value
                else -> item.note
            }
            if (s.value.trim() != old) vm.setText(section, id, key, s.value)
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = ::saveAndClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                details.filter { it.isNotBlank() }.forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Possédé", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Switch(checked = item.owned, onCheckedChange = { vm.toggle(section, id) })
                }
                if (item.owned && item.by.isNotBlank()) {
                    Text(
                        "Ajouté par ${item.by}" + (item.at?.let { " le ${formatDate(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (section == Section.COURANTES || section == Section.COMMEMO) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Doubles", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        FilledTonalIconButton(
                            onClick = { vm.changeDoubles(section, id, -1) },
                            enabled = item.doubles > 0,
                        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
                        Text(
                            item.doubles.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        FilledTonalIconButton(onClick = { vm.changeDoubles(section, id, 1) }) {
                            Icon(Icons.Default.Add, "Ajouter un double")
                        }
                    }
                }
                textFields.forEach { (key, label, numeric) ->
                    val s = edits.getValue(key)
                    OutlinedTextField(
                        value = s.value,
                        onValueChange = { s.value = it },
                        label = { Text(label) },
                        singleLine = true,
                        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = ::saveAndClose) { Text("Fermer") } },
    )
}
