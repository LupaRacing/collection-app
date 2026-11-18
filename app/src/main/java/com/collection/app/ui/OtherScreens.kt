package com.collection.app.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.collection.app.AppViewModel
import com.collection.app.data.Section

private val bookSections = listOf(Section.BECASSINE, Section.AGATHA)

@Composable
fun BooksScreen(vm: AppViewModel, onOpen: (OpenItem) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(OwnedFilter.ALL) }
    val state by vm.state.collectAsState()
    val section = bookSections[tab]
    val owned = state[section.key] ?: emptyMap()

    val terms = query.searchKey().split(' ').filter { it.isNotBlank() }
    val list = vm.catalog.books(section).filter { b ->
        val key = "${b.num ?: ""} ${b.title} ${b.year ?: ""} ${b.type} ${b.hero}".searchKey()
        val isOwned = owned[b.id]?.owned == true
        terms.all { key.contains(it) } && when (filter) {
            OwnedFilter.ALL -> true
            OwnedFilter.OWNED -> isOwned
            OwnedFilter.MISSING -> !isOwned
        }
    }

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            bookSections.forEachIndexed { i, s ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(s.label) })
            }
        }
        LazyColumn {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProgressRow(section.label, vm.ownedCount(state, section), vm.catalog.books(section).size, sectionColor(2 + tab))
                    SearchField(query, { query = it }, "Titre, année, héros…")
                    OwnedFilterChips(filter, { filter = it }, listOf("Tous", "Possédés", "Manquants"))
                }
            }
            items(list, key = { it.id }) { b ->
                ListItem(
                    leadingContent = { Checkbox(checked = owned[b.id]?.owned == true, onCheckedChange = { vm.toggle(section, b.id) }) },
                    headlineContent = { Text(b.title, fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text(
                            listOfNotNull(
                                b.num?.let { "N° $it" },
                                b.year?.toString(),
                                b.hero.takeIf { it.isNotBlank() } ?: b.type.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.clickable { onOpen(OpenItem(section, b.id)) },
                )
            }
        }
    }
}

/** Tout ce qui manque, collection par collection. Se met à jour en direct. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MissingScreen(vm: AppViewModel, onOpen: (OpenItem) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val state by vm.state.collectAsState()
    val c = vm.catalog
    val section = Section.entries[tab]
    val owned = state[section.key] ?: emptyMap()
    val terms = query.searchKey().split(' ').filter { it.isNotBlank() }
    fun matches(text: String) = terms.all { text.searchKey().contains(it) }

    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            Section.entries.forEachIndexed { i, s ->
                val missing = c.ids(s).size - vm.ownedCount(state, s)
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text("${s.label} ($missing)") })
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                SearchField(query, { query = it }, "Rechercher…", Modifier.padding(16.dp))
            }
            when (section) {
                Section.COURANTES -> {
                    val rows = c.countries.mapNotNull { country ->
                        val years = c.courantesYears(country).filter { owned[c.courantesId(country, it)]?.owned != true }
                        if (years.isEmpty() || !matches(country.name)) null else country to years
                    }
                    if (rows.isEmpty()) item { Complete() }
                    items(rows, key = { it.first.id }) { (country, years) ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(
                                "${country.name} — ${years.size} manquante${if (years.size > 1) "s" else ""}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                years.forEach { y ->
                                    AssistChip(
                                        onClick = { vm.toggle(Section.COURANTES, c.courantesId(country, y)) },
                                        label = { Text(y.toString()) },
                                    )
                                }
                            }
                            HorizontalDivider(Modifier.padding(top = 8.dp))
                        }
                    }
                }
                Section.COMMEMO -> {
                    val rows = c.commemos.filter { owned[it.id]?.owned != true && matches("${it.year} ${it.country} ${it.theme}") }
                    if (rows.isEmpty()) item { Complete() }
                    items(rows, key = { it.id }) { m ->
                        ListItem(
                            leadingContent = { Checkbox(checked = false, onCheckedChange = { vm.toggle(Section.COMMEMO, m.id) }) },
                            headlineContent = { Text("${m.country} · ${m.year}", fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text(m.theme, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.clickable { onOpen(OpenItem(Section.COMMEMO, m.id)) },
                        )
                    }
                }
                Section.BECASSINE, Section.AGATHA -> {
                    val rows = c.books(section).filter { owned[it.id]?.owned != true && matches("${it.num} ${it.title} ${it.year}") }
                    if (rows.isEmpty()) item { Complete() }
                    items(rows, key = { it.id }) { b ->
                        ListItem(
                            leadingContent = { Checkbox(checked = false, onCheckedChange = { vm.toggle(section, b.id) }) },
                            headlineContent = { Text(b.title, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text(listOfNotNull(b.num?.let { "N° $it" }, b.year?.toString()).joinToString(" · ")) },
                            modifier = Modifier.clickable { onOpen(OpenItem(section, b.id)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Complete() {
    Text(
        "Rien ne manque ici. 🎉",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(24.dp),
    )
}

@Composable
fun ActivityScreen(vm: AppViewModel) {
    val activity by vm.activity.collectAsState()
    if (activity.isEmpty()) {
        Text("Aucune activité pour l'instant.", Modifier.padding(24.dp))
        return
    }
    LazyColumn {
        items(activity, key = { it.id }) { a ->
            ListItem(
                headlineContent = {
                    Text(
                        buildString { append(a.who); append(" "); append(a.text) },
                    )
                },
                supportingContent = { Text(formatDate(a.at)) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
fun GroupScreen(vm: AppViewModel) {
    val members by vm.members.collectAsState()
    val context = LocalContext.current
    val code = vm.code ?: return
    var confirmLeave by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Code de la collection", style = MaterialTheme.typography.titleSmall)
                Text(code, fontSize = 40.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
                Text(
                    "Donne ce code aux personnes qui veulent participer.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "Rejoins notre collection de pièces et livres dans l'appli Collection avec le code : $code",
                        )
                    }
                    context.startActivity(Intent.createChooser(send, "Partager le code"))
                }) {
                    Icon(Icons.Default.Share, null)
                    Text("  Partager le code")
                }
            }
        }

        Text("Membres (${members.size})", style = MaterialTheme.typography.titleMedium)
        Card {
            Column {
                members.forEach { m ->
                    Row(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(m.name + if (m.name == vm.userName) " (toi)" else "")
                    }
                }
            }
        }

        Text("Connecté en tant que ${vm.userName}", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { confirmLeave = true }) { Text("Quitter cette collection sur ce téléphone") }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Quitter la collection ?") },
            text = {
                Text("La collection reste intacte pour les autres. Tu pourras la rejoindre à nouveau avec le code $code.")
            },
            confirmButton = { TextButton(onClick = { confirmLeave = false; vm.leaveCollection() }) { Text("Quitter") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Annuler") } },
        )
    }
}
