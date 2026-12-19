package com.collection.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.collection.app.AppViewModel
import com.collection.app.data.Bnf
import com.collection.app.data.Book
import com.collection.app.data.Series
import com.collection.app.data.Wikidata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

// shortcut: au-delà, le document Firestore de la série devient trop lourd ; à paginer si un jour utile.
private const val MAX_VOLUMES = 300

/** Barre de recherche de l'accueil : trouve une série (BD, romans…) et l'ajoute à la bibliothèque du groupe. */
@Composable
fun SeriesSearch(vm: AppViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Wikidata.Found>?>(null) } // null : rien cherché
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Wikidata.Found?>(null) }
    var useBnf by remember { mutableStateOf(false) } // l'utilisateur a demandé le catalogue BnF

    LaunchedEffect(query, useBnf) {
        results = null
        failed = false
        val q = query.trim()
        if (q.length < 3) return@LaunchedEffect
        if (!useBnf) delay(600) // attendre la fin de la frappe
        searching = true
        try {
            val wiki = if (useBnf) emptyList() else Wikidata.search(q).filter { it.title != it.id } // sans nom : inutilisable
            // Wikidata ne connaît pas les séries peu connues : catalogue de la BnF en secours.
            results = wiki.ifEmpty { Bnf.search(q) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        } finally {
            searching = false
        }
    }

    val soft = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(query, { query = it; useBnf = false }, "Ajouter une collection : Astérix, Tintin…")
        when {
            searching -> Text("Recherche…", style = soft, color = lib.inkSoft)
            failed -> Text("Recherche impossible. Vérifiez la connexion.", style = soft, color = lib.accent)
            results?.isEmpty() == true -> Text("Aucune série trouvée.", style = soft, color = lib.inkSoft)
        }
        results?.take(6)?.forEach { f ->
            val added = vm.catalog.series.any { it.id == f.id }
            LibraryCard(onClick = if (added) null else ({ picked = f })) {
                Column(Modifier.padding(14.dp)) {
                    Text(f.title, style = MaterialTheme.typography.titleMedium, color = lib.ink)
                    Text(
                        listOf(f.description, "${f.count} volumes", if (added) "déjà dans la bibliothèque" else "")
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = lib.inkSoft,
                    )
                }
            }
        }
        if (!useBnf && results?.any { it.volumes == null } == true) {
            TextButton(onClick = { useBnf = true }) {
                Text("Pas la bonne ? Chercher dans le catalogue de la BnF", color = lib.accent, fontStyle = FontStyle.Italic)
            }
        }
    }

    picked?.let { f ->
        AddSeriesDialog(f, onDismiss = { picked = null }) { books ->
            vm.addSeries(Series(f.id, f.title, books))
            picked = null
            query = ""
        }
    }
}

/** Aperçu des volumes trouvés, puis ajout. */
@Composable
private fun AddSeriesDialog(found: Wikidata.Found, onDismiss: () -> Unit, onAdd: (List<Book>) -> Unit) {
    var books by remember(found.id) { mutableStateOf(found.volumes) }
    var failed by remember(found.id) { mutableStateOf(false) }
    LaunchedEffect(found.id) {
        if (books != null) return@LaunchedEffect
        try {
            books = Wikidata.volumes(found.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    val list = books
    val tooMany = list != null && list.size > MAX_VOLUMES

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lib.card,
        titleContentColor = lib.ink,
        textContentColor = lib.ink,
        title = { Text(found.title) },
        text = {
            Column(
                Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val soft = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic)
                when {
                    failed -> Text("Impossible de charger les volumes. Vérifiez la connexion.", style = soft, color = lib.accent)
                    list == null -> Text("Chargement des volumes…", style = soft, color = lib.inkSoft)
                    tooMany -> Text("Trop de volumes (${list.size}) : ce n'est sans doute pas une série à collectionner.", style = soft, color = lib.accent)
                    list.isEmpty() -> Text("Aucun volume trouvé.", style = soft, color = lib.inkSoft)
                    else -> list.forEach { b ->
                        Text(
                            (b.num?.let { "$it. " } ?: "") + b.title + (b.year?.let { " ($it)" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !list.isNullOrEmpty() && !tooMany, onClick = { onAdd(list!!) }) {
                Text("Ajouter" + (list?.let { " (${it.size})" } ?: ""), color = lib.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = lib.inkSoft) } },
    )
}
