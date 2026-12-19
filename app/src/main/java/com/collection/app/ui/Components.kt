package com.collection.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = lib.ink, modifier = Modifier.weight(1f))
            Text(
                "$owned / $total",
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = lib.inkSoft,
            )
            Text(
                "  ${percent(owned, total)}",
                style = MaterialTheme.typography.titleSmall,
                color = color,
            )
        }
        GoldBar(if (total == 0) 0f else owned.toFloat() / total, color = color)
    }
}

@Composable
fun libraryFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = lib.gold,
    unfocusedBorderColor = lib.rule,
    focusedLabelColor = lib.gold,
    cursorColor = lib.accent,
    focusedContainerColor = lib.card,
    unfocusedContainerColor = lib.card.copy(alpha = 0.7f),
    focusedLeadingIconColor = lib.gold,
    unfocusedLeadingIconColor = lib.inkSoft,
)

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, fontStyle = FontStyle.Italic) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Clear, "Effacer") }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = libraryFieldColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

enum class OwnedFilter(val label: String) { ALL("Toutes"), OWNED("Possédées"), MISSING("Manquantes") }

@Composable
fun OwnedFilterChips(selected: OwnedFilter, onSelect: (OwnedFilter) -> Unit, labels: List<String>? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OwnedFilter.entries.forEachIndexed { i, f ->
            FilterChip(
                selected = selected == f,
                onClick = { onSelect(f) },
                label = { Text(labels?.get(i) ?: f.label) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.Transparent,
                    labelColor = lib.inkSoft,
                    selectedContainerColor = lib.leather,
                    selectedLabelColor = lib.goldBright,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected == f,
                    borderColor = lib.rule,
                    selectedBorderColor = lib.gold,
                ),
            )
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
        else -> {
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
            textFields += Triple(
                "note",
                when (section) {
                    Section.BECASSINE -> "Année de la BD"
                    Section.AGATHA -> "Collection du livre"
                    else -> "Note (édition, état…)"
                },
                false,
            )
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

    var confirmRemoveVolume by remember { mutableStateOf(false) }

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
        containerColor = lib.card,
        titleContentColor = lib.ink,
        textContentColor = lib.ink,
        icon = {
            when (section) {
                Section.COURANTES -> CoinPhoto(
                    id.substringBeforeLast('_'),
                    id.substringAfterLast('_').toIntOrNull(),
                    item.owned,
                    Modifier.size(140.dp),
                )
                Section.COMMEMO -> CommemoPhoto(id, item.owned, Modifier.size(140.dp))
                else -> BookCover(
                    id,
                    item.owned,
                    sectionColor(catalog.sections.indexOf(section).coerceAtLeast(2)),
                    Modifier.size(width = 130.dp, height = 180.dp),
                    catalog.book(id)?.cover,
                    vm.customCovers[id],
                ) { vm.loadCustomCover(id) }
            }
        },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                details.filter { it.isNotBlank() }.forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Possédé", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Switch(
                        checked = item.owned,
                        onCheckedChange = { vm.toggle(section, id) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = lib.leather,
                            checkedThumbColor = lib.goldBright,
                            checkedBorderColor = lib.gold,
                        ),
                    )
                }
                if (item.owned && item.by.isNotBlank()) {
                    Text(
                        "Ajouté par ${item.by}" + (item.at?.let { " le ${formatDate(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (section.isBooks) CoverChooser(vm, section, id, title)
                if (item.owned && section.isBooks) {
                    BookPhotoSection(vm, section, id)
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
                    if (section == Section.AGATHA && key == "note") {
                        CollectionPicker(s, label)
                        return@forEach
                    }
                    if (section == Section.BECASSINE && key == "note") {
                        YearPicker(s, label, fromYear = catalog.book(id)?.year ?: 1913)
                        return@forEach
                    }
                    OutlinedTextField(
                        value = s.value,
                        onValueChange = { s.value = it },
                        label = { Text(label) },
                        singleLine = true,
                        colors = libraryFieldColors(),
                        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (vm.canRemoveVolume(section, id)) {
                    TextButton(onClick = { confirmRemoveVolume = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Retirer ce volume de la collection", color = lib.inkSoft)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::saveAndClose, colors = ButtonDefaults.textButtonColors(contentColor = lib.accent)) {
                Text("Fermer")
            }
        },
    )

    // Après la fiche : s'affiche par-dessus.
    if (confirmRemoveVolume) {
        AlertDialog(
            onDismissRequest = { confirmRemoveVolume = false },
            containerColor = lib.card,
            title = { Text("Retirer « $title » ?") },
            text = { Text("Le volume disparaît de la collection pour tout le groupe.") },
            confirmButton = {
                TextButton(onClick = { confirmRemoveVolume = false; onDismiss(); vm.removeVolume(section, id) }) {
                    Text("Retirer", color = lib.accent)
                }
            },
            dismissButton = { TextButton(onClick = { confirmRemoveVolume = false }) { Text("Annuler", color = lib.inkSoft) } },
        )
    }
}
