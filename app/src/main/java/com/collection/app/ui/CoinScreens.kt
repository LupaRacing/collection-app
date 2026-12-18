package com.collection.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.collection.app.AppViewModel
import com.collection.app.data.Country
import com.collection.app.data.Section

private val parchmentText = Color(0xFFF6EBD0)

@Composable
fun DashboardScreen(vm: AppViewModel, onShowActivity: () -> Unit, onOpenSection: (Section) -> Unit) {
    val state by vm.state.collectAsState()
    val activity by vm.activity.collectAsState()
    val members by vm.members.collectAsState()
    val collectionName by vm.collectionName.collectAsState()

    val sections = vm.catalog.sections
    val rows = sections.map { Triple(it, vm.ownedCount(state, it), vm.catalog.ids(it).size) }
    val owned = rows.sumOf { it.second }
    val total = rows.sumOf { it.third }
    val shortTitles = mapOf(
        Section.COURANTES to "2 €\ncourantes",
        Section.COMMEMO to "2 €\ncommé-\nmoratives",
        Section.BECASSINE to "Bécassine",
        Section.AGATHA to "Agatha\nChristie",
    )

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item {
            LeatherPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "EX-LIBRIS",
                            fontFamily = Lora,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 3.sp,
                            color = lib.goldBright,
                        )
                        Text(
                            collectionName.ifBlank { "Notre collection" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = parchmentText,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "$owned pièces et ouvrages\nsur $total",
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = parchmentText.copy(alpha = 0.85f),
                        )
                        if (members.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                members.joinToString(" · ") { it.name },
                                style = MaterialTheme.typography.labelMedium,
                                color = lib.goldBright.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    ProgressRing(if (total == 0) 0f else owned.toFloat() / total, size = 104.dp) {
                        Text(
                            percent(owned, total),
                            fontFamily = Playfair,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            color = lib.goldBright,
                        )
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionHeading("La bibliothèque", subtitle = "Touchez un volume pour l'ouvrir")
                Shelf(
                    books = rows.mapIndexed { i, (s, o, t) -> ShelfBook(shortTitles[s] ?: s.label, o, t, lib.spines[i % lib.spines.size]) },
                    onClick = { onOpenSection(sections[it]) },
                )
                SeriesSearch(vm)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionHeading("Registre des acquisitions")
                LibraryCard {
                    if (activity.isEmpty()) {
                        Text(
                            "Le registre est encore vierge.",
                            Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = lib.inkSoft,
                        )
                    }
                    activity.take(5).forEachIndexed { i, a ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = lib.rule.copy(alpha = 0.6f))
                        RegisterLine(a.who, a.text, formatDate(a.at))
                    }
                    TextButton(onClick = onShowActivity, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Consulter tout le registre", color = lib.accent, fontStyle = FontStyle.Italic)
                    }
                }
            }
        }
    }
}

/** Une ligne du registre : « Paulo a ajouté … », date en italique. */
@Composable
fun RegisterLine(who: String, text: String, date: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(
            buildAnnotated(who, text),
            style = MaterialTheme.typography.bodyLarge,
            color = lib.ink,
        )
        Text(date, style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = lib.inkSoft)
    }
}

private fun buildAnnotated(who: String, text: String) = androidx.compose.ui.text.buildAnnotatedString {
    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold))
    append(who)
    pop()
    append(" ")
    append(text)
}

@Composable
fun CourantesScreen(vm: AppViewModel, onSelect: (Country) -> Unit) {
    val state by vm.state.collectAsState()
    val owned = state[Section.COURANTES.key] ?: emptyMap()
    val color = sectionColor(0)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            LibraryCard {
                ProgressRow(
                    "Toutes les pièces courantes",
                    vm.ownedCount(state, Section.COURANTES),
                    vm.catalog.ids(Section.COURANTES).size,
                    color,
                    Modifier.padding(18.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        items(vm.catalog.countries, key = { it.id }) { c ->
            val years = vm.catalog.courantesYears(c)
            val count = years.count { owned[vm.catalog.courantesId(c, it)]?.owned == true }
            LibraryCard(onClick = { onSelect(c) }) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoinPhoto(c.id, null, owned = count > 0, modifier = Modifier.size(46.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        ProgressRow(c.name, count, years.size, color)
                        Text(
                            "depuis ${c.firstYear}",
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = lib.inkSoft,
                        )
                    }
                }
            }
        }
    }
}

/** Médaillier d'un pays : un appui coche/décoche, un appui long ouvre la fiche. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CountryScreen(vm: AppViewModel, country: Country, onOpen: (OpenItem) -> Unit) {
    val state by vm.state.collectAsState()
    val owned = state[Section.COURANTES.key] ?: emptyMap()
    val years = vm.catalog.courantesYears(country)
    val count = years.count { owned[vm.catalog.courantesId(country, it)]?.owned == true }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(84.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LibraryCard {
                    ProgressRow("Médaillier", count, years.size, sectionColor(0), Modifier.padding(18.dp))
                }
                Text(
                    "Touchez une pièce pour l'ajouter · appui long pour les doubles",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = lib.inkSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(years, key = { it }) { y ->
            val id = vm.catalog.courantesId(country, y)
            val s = owned[id]
            val isOwned = s?.owned == true
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.combinedClickable(
                    onClick = { vm.toggle(Section.COURANTES, id) },
                    onLongClick = { onOpen(OpenItem(Section.COURANTES, id)) },
                ),
            ) {
                CoinPhoto(country.id, y, isOwned, Modifier.fillMaxWidth(0.86f).aspectRatio(1f))
                Spacer(Modifier.height(4.dp))
                Text(
                    y.toString(),
                    fontFamily = Playfair,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = if (isOwned) lib.goldBright else lib.inkSoft,
                )
                Text(
                    if ((s?.doubles ?: 0) > 0) "+${s!!.doubles} double${if (s.doubles > 1) "s" else ""}" else " ",
                    style = MaterialTheme.typography.labelSmall,
                    color = lib.accent,
                )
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

    // Tri par année obligatoire : chaque intertitre d'année doit être unique dans la liste.
    val indexed = remember {
        vm.catalog.commemos.sortedBy { it.year }.map { it to "${it.year} ${it.country} ${it.theme}".searchKey() }
    }
    val terms = query.searchKey().split(' ').filter { it.isNotBlank() }
    val list = indexed.filter { (c, key) ->
        val isOwned = owned[c.id]?.owned == true
        terms.all { key.contains(it) } && when (filter) {
            OwnedFilter.ALL -> true
            OwnedFilter.OWNED -> isOwned
            OwnedFilter.MISSING -> !isOwned
        }
    }.map { it.first }

    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LibraryCard {
                    ProgressRow("Commémoratives", vm.ownedCount(state, Section.COMMEMO), vm.catalog.commemos.size, sectionColor(1), Modifier.padding(18.dp))
                }
                SearchField(query, { query = it }, "Pays, année, thème…")
                OwnedFilterChips(filter, { filter = it })
                Text(
                    "${list.size} pièce${if (list.size > 1) "s" else ""}",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = lib.inkSoft,
                )
            }
        }
        var lastYear: Int? = null
        list.forEach { c ->
            if (c.year != lastYear) {
                lastYear = c.year
                item(key = "y${c.year}") { Box(Modifier.animateItem()) { YearHeader(c.year) } }
            }
            item(key = c.id) {
                val s = owned[c.id]
                CatalogRow(
                    leading = {
                        ToggleTarget({ vm.toggle(Section.COMMEMO, c.id) }) { CommemoPhoto(c.id, s?.owned == true, Modifier.size(44.dp)) }
                    },
                    title = c.country,
                    subtitle = c.theme,
                    trailing = if ((s?.doubles ?: 0) > 0) "+${s!!.doubles}" else null,
                    onClick = { onOpen(OpenItem(Section.COMMEMO, c.id)) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

/** Intertitre d'année dans une liste, entre deux filets. */
@Composable
fun YearHeader(year: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f), color = lib.rule)
        Text(
            year.toString(),
            fontFamily = Playfair,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = lib.gold,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(Modifier.weight(1f), color = lib.rule)
    }
}

/** Ligne de catalogue : symbole à cocher, titre, sous-titre en italique. */
@Composable
fun CatalogRow(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = lib.ink)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = lib.inkSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = lib.accent)
        }
    }
}
