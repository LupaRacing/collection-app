package com.collection.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.collection.app.AppViewModel
import com.collection.app.data.Country
import com.collection.app.data.Section

@Composable
fun DashboardScreen(vm: AppViewModel, onShowActivity: () -> Unit) {
    val state by vm.state.collectAsState()
    val activity by vm.activity.collectAsState()
    val members by vm.members.collectAsState()

    val rows = Section.entries.map { Triple(it.label, vm.ownedCount(state, it), vm.catalog.ids(it).size) }
    val owned = rows.sumOf { it.second }
    val total = rows.sumOf { it.third }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Avancement total", style = MaterialTheme.typography.titleMedium)
                    Text(percent(owned, total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text("$owned éléments sur $total", style = MaterialTheme.typography.bodyMedium)
                    if (members.isNotEmpty()) {
                        Text(
                            "${members.size} membre${if (members.size > 1) "s" else ""} : ${members.joinToString { it.name }}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    rows.forEachIndexed { i, (label, o, t) -> ProgressRow(label, o, t, sectionColor(i)) }
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(vertical = 12.dp)) {
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Derniers ajouts", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = onShowActivity) { Text("Tout voir") }
                    }
                    if (activity.isEmpty()) {
                        Text("Rien pour l'instant.", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    activity.take(5).forEach { a ->
                        ListItem(
                            headlineContent = { Text("${a.who} ${a.text}") },
                            supportingContent = { Text(formatDate(a.at)) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CourantesScreen(vm: AppViewModel, onSelect: (Country) -> Unit) {
    val state by vm.state.collectAsState()
    val owned = state[Section.COURANTES.key] ?: emptyMap()
    val color = sectionColor(0)

    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        item {
            ProgressRow(
                "Toutes les pièces courantes",
                vm.ownedCount(state, Section.COURANTES),
                vm.catalog.ids(Section.COURANTES).size,
                color,
                Modifier.padding(16.dp),
            )
            HorizontalDivider()
        }
        items(vm.catalog.countries, key = { it.id }) { c ->
            val years = vm.catalog.courantesYears(c)
            val count = years.count { owned[vm.catalog.courantesId(c, it)]?.owned == true }
            Surface(onClick = { onSelect(c) }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    ProgressRow(c.name, count, years.size, color)
                    Text(
                        "depuis ${c.firstYear}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Grille des années d'un pays : un appui coche/décoche, un appui long ouvre la fiche. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CountryScreen(vm: AppViewModel, country: Country, onOpen: (OpenItem) -> Unit) {
    val state by vm.state.collectAsState()
    val owned = state[Section.COURANTES.key] ?: emptyMap()
    val years = vm.catalog.courantesYears(country)
    val count = years.count { owned[vm.catalog.courantesId(country, it)]?.owned == true }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(76.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressRow("Possédées", count, years.size, sectionColor(0))
                Text(
                    "Appuie sur une année pour la cocher. Appui long pour les doubles.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(years, key = { it }) { y ->
            val id = vm.catalog.courantesId(country, y)
            val s = owned[id]
            val isOwned = s?.owned == true
            val colors = MaterialTheme.colorScheme
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isOwned) colors.primary else colors.surfaceVariant,
                contentColor = if (isOwned) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier
                    .height(64.dp)
                    .combinedClickable(
                        onClick = { vm.toggle(Section.COURANTES, id) },
                        onLongClick = { onOpen(OpenItem(Section.COURANTES, id)) },
                    ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(y.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if ((s?.doubles ?: 0) > 0) {
                            Text("+${s!!.doubles} double${if (s.doubles > 1) "s" else ""}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CommemoScreen(vm: AppViewModel, onOpen: (OpenItem) -> Unit) {
    val state by vm.state.collectAsState()
    val owned = state[Section.COMMEMO.key] ?: emptyMap()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(OwnedFilter.ALL) }

    val indexed = remember { vm.catalog.commemos.map { it to "${it.year} ${it.country} ${it.theme}".searchKey() } }
    val terms = query.searchKey().split(' ').filter { it.isNotBlank() }
    val list = indexed.filter { (c, key) ->
        val isOwned = owned[c.id]?.owned == true
        terms.all { key.contains(it) } && when (filter) {
            OwnedFilter.ALL -> true
            OwnedFilter.OWNED -> isOwned
            OwnedFilter.MISSING -> !isOwned
        }
    }.map { it.first }

    LazyColumn {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ProgressRow("Commémoratives", vm.ownedCount(state, Section.COMMEMO), vm.catalog.commemos.size, sectionColor(1))
                SearchField(query, { query = it }, "Pays, année, thème…")
                OwnedFilterChips(filter, { filter = it })
                Text("${list.size} pièce${if (list.size > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall)
            }
        }
        items(list, key = { it.id }) { c ->
            val s = owned[c.id]
            ListItem(
                leadingContent = {
                    Checkbox(checked = s?.owned == true, onCheckedChange = { vm.toggle(Section.COMMEMO, c.id) })
                },
                headlineContent = { Text("${c.country} · ${c.year}", fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(c.theme, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                trailingContent = {
                    if ((s?.doubles ?: 0) > 0) Text("+${s!!.doubles}", textAlign = TextAlign.End)
                },
                modifier = Modifier.clickable { onOpen(OpenItem(Section.COMMEMO, c.id)) },
            )
        }
    }
}
