package com.collection.app.ui

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.collection.app.AppViewModel
import com.collection.app.data.Section


@Composable
private fun LibraryTabs(selected: Int, labels: List<String>, scrollable: Boolean, onSelect: (Int) -> Unit) {
    val indicator: @Composable (List<androidx.compose.material3.TabPosition>) -> Unit = { positions ->
        TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(positions[selected]), height = 2.dp, color = lib.gold)
    }
    val divider: @Composable () -> Unit = { HorizontalDivider(color = lib.rule) }
    val tabs: @Composable () -> Unit = {
        labels.forEachIndexed { i, label ->
            Tab(
                selected = selected == i,
                onClick = { onSelect(i) },
                selectedContentColor = lib.accent,
                unselectedContentColor = lib.inkSoft,
                text = {
                    Text(
                        label,
                        fontFamily = if (selected == i) Playfair else Lora,
                        fontWeight = if (selected == i) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 15.sp,
                    )
                },
            )
        }
    }
    if (scrollable) {
        ScrollableTabRow(selected, containerColor = Color.Transparent, edgePadding = 8.dp, indicator = indicator, divider = divider, tabs = tabs)
    } else {
        TabRow(selected, containerColor = Color.Transparent, indicator = indicator, divider = divider, tabs = tabs)
    }
}

@Composable
fun BooksScreen(vm: AppViewModel, onOpen: (OpenItem) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(OwnedFilter.ALL) }
    var confirmRemove by remember { mutableStateOf(false) }
    var addingVolume by remember { mutableStateOf(false) }
    val state by vm.state.collectAsState()
    val bookSections = vm.catalog.sections.filter { it.isBooks }
    val tab = bookSections.indexOf(vm.booksSection).coerceAtLeast(0)
    val section = bookSections[tab]
    val series = vm.catalog.series.firstOrNull { it.section == section }
    val owned = state[section.key] ?: emptyMap()
    val spine = sectionColor(2 + tab)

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

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lookingUp by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf<String?>(null) }
    fun scanBook() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13).build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { code ->
                lookingUp = true
                scope.launch {
                    val (hit, title) = vm.findByIsbn(code.rawValue.orEmpty())
                    lookingUp = false
                    if (hit != null) {
                        vm.booksSection = hit.first
                        onOpen(OpenItem(hit.first, hit.second.id))
                    } else {
                        scanMessage = if (title != null) {
                            "« $title » n'est dans aucune de vos collections.\n\nAjoutez sa série avec la recherche de l'accueil, ou ce volume avec le bouton +."
                        } else {
                            "Ce code-barres n'a été trouvé nulle part (ou il n'y a pas de connexion internet)."
                        }
                    }
                }
            }
            .addOnFailureListener { scanMessage = "Le scanner n'a pas pu s'ouvrir : ${it.localizedMessage}" }
    }
    var completing by remember { mutableStateOf<List<CoverTarget>>(emptyList()) }
    // Sans couverture : ni choisie, ni livrée avec l'appli, ni trouvée en ligne.
    val missingCovers = vm.catalog.books(section).filter { b ->
        vm.customCovers[b.id] == null && b.cover.isNullOrEmpty() && CoinImages.coverFile(context, b.id) == null
    }.map { CoverTarget(it.id, (it.num?.let { n -> "$n. " } ?: "") + it.title, coverQuery(it.title, section)) }

    Column(Modifier.fillMaxSize()) {
        LibraryTabs(tab, bookSections.map { it.label }, scrollable = bookSections.size > 2) { vm.booksSection = bookSections[it] }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LibraryCard {
                        ProgressRow(section.label, vm.ownedCount(state, section), vm.catalog.books(section).size, spine, Modifier.padding(18.dp))
                    }
                    SearchField(query, { query = it }, "Titre, année, héros…")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            OwnedFilterChips(filter, { filter = it }, listOf("Tous", "Possédés", "Manquants"))
                        }
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = { scanBook() },
                            colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = lib.leather,
                                contentColor = lib.goldBright,
                            ),
                        ) { Icon(BarcodeIcon, "Scanner le code-barres d'un livre") }
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = { addingVolume = true },
                            colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = lib.leather,
                                contentColor = lib.goldBright,
                            ),
                        ) { Icon(androidx.compose.material.icons.Icons.Default.Add, "Ajouter un volume") }
                    }
                }
            }
            if (missingCovers.isNotEmpty()) {
                item {
                    if (vm.searchingCovers) {
                        Text(
                            "Recherche des couvertures en cours…",
                            color = lib.inkSoft,
                            fontStyle = FontStyle.Italic,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        )
                    } else {
                        TextButton(onClick = { completing = missingCovers }, modifier = Modifier.fillMaxWidth()) {
                            Text("Compléter les couvertures manquantes (${missingCovers.size})", color = lib.accent)
                        }
                    }
                }
            }
            if (series != null) {
                item {
                    TextButton(onClick = { confirmRemove = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Retirer la collection « ${series.title} »", color = lib.inkSoft, fontStyle = FontStyle.Italic)
                    }
                }
            }
            items(list, key = { it.id }) { b ->
                CatalogRow(
                    leading = {
                        CoverToggle({ vm.toggle(section, b.id) }) {
                            BookCover(b.id, owned[b.id]?.owned == true, spine, Modifier.size(width = 40.dp, height = 56.dp), b.cover, vm.customCovers[b.id]) {
                                vm.loadCustomCover(b.id)
                            }
                        }
                    },
                    title = (b.num?.let { "$it. " } ?: "") + b.title,
                    subtitle = listOfNotNull(
                        b.year?.toString(),
                        b.hero.takeIf { it.isNotBlank() } ?: b.type.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    onClick = { onOpen(OpenItem(section, b.id)) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    if (confirmRemove && series != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = lib.card,
            title = { Text("Retirer « ${series.title} » ?") },
            text = { Text("La collection et ce qui y est coché seront retirés pour tout le groupe.") },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; vm.removeSeries(series) }) { Text("Retirer", color = lib.accent) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Annuler", color = lib.inkSoft) } },
        )
    }

    if (lookingUp) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = lib.card,
            title = { Text("Recherche du livre…") },
            text = { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth(), color = lib.accent) },
            confirmButton = {},
        )
    }
    scanMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { scanMessage = null },
            containerColor = lib.card,
            title = { Text("Livre scanné") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { scanMessage = null }) { Text("OK", color = lib.accent) } },
        )
    }

    if (completing.isNotEmpty()) {
        ImageSearchDialog(completing, onDismiss = { completing = emptyList() }) { target, url ->
            vm.saveCoverInBackground(section, target.id, url)
        }
    }

    if (addingVolume) {
        AddVolumeDialog(section.label, onDismiss = { addingVolume = false }) { title, num, year ->
            vm.addVolume(section, title, num, year)
            addingVolume = false
        }
    }
}

/** Ajout à la main d'un volume oublié par la recherche. */
@Composable
private fun AddVolumeDialog(seriesTitle: String, onDismiss: () -> Unit, onAdd: (String, Int?, Int?) -> Unit) {
    var title by remember { mutableStateOf("") }
    var num by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    val digits = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lib.card,
        title = { Text("Ajouter un volume à « $seriesTitle »") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    title, { title = it.take(120) }, label = { Text("Titre") }, singleLine = true,
                    colors = libraryFieldColors(), modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        num, { num = it.filter(Char::isDigit).take(4) }, label = { Text("N°") }, singleLine = true,
                        keyboardOptions = digits, colors = libraryFieldColors(), modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.OutlinedTextField(
                        year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Année") }, singleLine = true,
                        keyboardOptions = digits, colors = libraryFieldColors(), modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = { onAdd(title, num.toIntOrNull(), year.toIntOrNull()) }) {
                Text("Ajouter", color = lib.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = lib.inkSoft) } },
    )
}

/** Tout ce qui manque, collection par collection. Se met à jour en direct. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MissingScreen(vm: AppViewModel, onOpen: (OpenItem) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val state by vm.state.collectAsState()
    val c = vm.catalog
    val sections = c.sections
    val shown = tab.coerceAtMost(sections.lastIndex) // une série a pu être retirée
    val section = sections[shown]
    val owned = state[section.key] ?: emptyMap()
    val terms = query.searchKey().split(' ').filter { it.isNotBlank() }
    fun matches(text: String) = terms.all { text.searchKey().contains(it) }
    val bookSpine = sectionColor(shown)
    val context = LocalContext.current
    var sharing by remember { mutableStateOf<Set<Section>?>(null) } // collections cochées pour le partage

    sharing?.let { chosen ->
        AlertDialog(
            onDismissRequest = { sharing = null },
            containerColor = lib.card,
            title = { Text("Partager les manquants") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { sharing = if (chosen.size == sections.size) emptySet() else sections.toSet() }) {
                        Text(if (chosen.size == sections.size) "Tout décocher" else "Tout cocher", color = lib.accent)
                    }
                    sections.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { sharing = if (s in chosen) chosen - s else chosen + s },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Checkbox(checked = s in chosen, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text("${s.label} (${c.ids(s).size - vm.ownedCount(state, s)})", color = lib.ink)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = chosen.isNotEmpty(),
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, vm.missingText(sections.filter { it in chosen }))
                        }
                        context.startActivity(Intent.createChooser(send, "Partager les manquants"))
                        sharing = null
                    },
                ) { Text("Partager", color = lib.accent) }
            },
            dismissButton = { TextButton(onClick = { sharing = null }) { Text("Annuler", color = lib.inkSoft) } },
        )
    }

    Column(Modifier.fillMaxSize()) {
        LibraryTabs(
            shown,
            sections.map { s -> "${s.label} (${c.ids(s).size - vm.ownedCount(state, s)})" },
            scrollable = true,
        ) { tab = it }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(query, { query = it }, "Rechercher…", Modifier.weight(1f))
                    androidx.compose.material3.IconButton(onClick = { sharing = setOf(section) }) {
                        Icon(Icons.Default.Share, "Partager la liste des manquants", tint = lib.accent)
                    }
                }
            }
            when (section) {
                Section.COURANTES -> {
                    val rows = c.countries.mapNotNull { country ->
                        val years = c.courantesYears(country).filter { owned[c.courantesId(country, it)]?.owned != true }
                        if (years.isEmpty() || !matches(country.name)) null else country to years
                    }
                    if (rows.isEmpty()) item { Complete() }
                    items(rows, key = { it.first.id }) { (country, years) ->
                        LibraryCard(Modifier.animateItem().padding(horizontal = 16.dp, vertical = 6.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CoinPhoto(country.id, null, owned = false, modifier = Modifier.size(36.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(country.name, style = MaterialTheme.typography.titleMedium, color = lib.ink, modifier = Modifier.weight(1f))
                                    Text(
                                        "${years.size} manquante${if (years.size > 1) "s" else ""}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                        color = lib.inkSoft,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    years.forEach { y ->
                                        ToggleTarget({ vm.toggle(Section.COURANTES, c.courantesId(country, y)) }) {
                                            Coin(false, Modifier.size(46.dp), label = y.toString(), small = true)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Section.COMMEMO -> {
                    val rows = c.commemos.filter { owned[it.id]?.owned != true && matches("${it.year} ${it.country} ${it.theme}") }
                    if (rows.isEmpty()) item { Complete() }
                    items(rows, key = { it.id }) { m ->
                        CatalogRow(
                            leading = { ToggleTarget({ vm.toggle(Section.COMMEMO, m.id) }) { CommemoPhoto(m.id, false, Modifier.size(44.dp)) } },
                            title = "${m.country} · ${m.year}",
                            subtitle = m.theme,
                            onClick = { onOpen(OpenItem(Section.COMMEMO, m.id)) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                else -> {
                    val spine = bookSpine
                    val rows = c.books(section).filter { owned[it.id]?.owned != true && matches("${it.num} ${it.title} ${it.year}") }
                    if (rows.isEmpty()) item { Complete() }
                    items(rows, key = { it.id }) { b ->
                        CatalogRow(
                            leading = {
                                CoverToggle({ vm.toggle(section, b.id) }) {
                                    BookCover(b.id, false, spine, Modifier.size(width = 40.dp, height = 56.dp), b.cover, vm.customCovers[b.id]) {
                                        vm.loadCustomCover(b.id)
                                    }
                                }
                            },
                            title = (b.num?.let { "$it. " } ?: "") + b.title,
                            subtitle = b.year?.toString() ?: "",
                            onClick = { onOpen(OpenItem(section, b.id)) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Complete() {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Collection complète", style = MaterialTheme.typography.titleLarge, color = lib.gold)
        Spacer(Modifier.height(6.dp))
        Ornament()
        Spacer(Modifier.height(6.dp))
        Text("Rien ne manque sur ce rayon.", style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = lib.inkSoft)
    }
}

@Composable
fun ActivityScreen(vm: AppViewModel) {
    val activity by vm.activity.collectAsState()
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            LibraryCard {
                if (activity.isEmpty()) {
                    Text(
                        "Le registre est encore vierge.",
                        Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = lib.inkSoft,
                    )
                }
                activity.forEachIndexed { i, a ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = lib.rule.copy(alpha = 0.6f))
                    RegisterLine(a.who, a.text, formatDate(a.at))
                }
            }
        }
    }
}

@Composable
fun GroupScreen(vm: AppViewModel) {
    val members by vm.members.collectAsState()
    val context = LocalContext.current
    val code = vm.code ?: return
    var confirmLeave by remember { mutableStateOf(false) }
    val parchment = Color(0xFFF6EBD0)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        LeatherPanel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("CODE DE LA COLLECTION", fontFamily = Lora, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 3.sp, color = lib.goldBright)
                Text(code, fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = 8.sp, color = parchment)
                Ornament(color = lib.goldBright)
                Text(
                    "Confiez ce code aux personnes qui souhaitent participer.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = parchment.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Rejoins notre collection de pièces et livres dans l'appli Collection avec le code : $code\n" +
                                    "Télécharger l'appli : https://github.com/LupaRacing/collection-app-releases/releases/latest/download/collection.apk",
                            )
                        }
                        context.startActivity(Intent.createChooser(send, "Partager le code"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lib.goldBright, contentColor = lib.leatherDark),
                ) {
                    Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Partager le code")
                }
            }
        }

        CollectionNameCard(vm)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeading("Les membres", subtitle = "${members.size} collectionneur${if (members.size > 1) "s" else ""}")
            LibraryCard {
                members.forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = lib.rule.copy(alpha = 0.6f))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(m.name, style = MaterialTheme.typography.bodyLarge, color = lib.ink, modifier = Modifier.weight(1f))
                        if (m.name == vm.userName) {
                            Text("vous", style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = lib.gold)
                        }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Connecté en tant que ${vm.userName}",
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = lib.inkSoft,
            )
            OutlinedButton(
                onClick = { confirmLeave = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = lib.accent),
                border = androidx.compose.foundation.BorderStroke(1.dp, lib.rule),
            ) { Text("Quitter cette collection sur ce téléphone") }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            containerColor = lib.card,
            title = { Text("Quitter la collection ?") },
            text = {
                Text("La collection reste intacte pour les autres. Vous pourrez la rejoindre à nouveau avec le code $code.")
            },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; vm.leaveCollection() }) { Text("Quitter", color = lib.accent) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Annuler", color = lib.inkSoft) } },
        )
    }
}

/** Nom de la collection, affiché en grand sur l'accueil ; modifiable par n'importe quel membre. */
@Composable
private fun CollectionNameCard(vm: AppViewModel) {
    val current by vm.collectionName.collectAsState()
    var text by remember(current) { mutableStateOf(current) }
    val changed = text.trim() != current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Nom de la collection", subtitle = "Affiché sur l'accueil de tous les membres")
        LibraryCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(40) },
                    placeholder = { Text("Notre collection", fontStyle = FontStyle.Italic) },
                    singleLine = true,
                    colors = libraryFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { vm.renameCollection(text) },
                    enabled = changed,
                    colors = ButtonDefaults.buttonColors(containerColor = lib.leather, contentColor = lib.goldBright),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Enregistrer le nom") }
            }
        }
    }
}

/** Code-barres (pas d'icône de ce genre dans material-icons-core). */
private val BarcodeIcon = materialIcon("Barcode") {
    materialPath {
        listOf(2f to 2f, 5f to 1f, 7f to 2f, 10f to 1f, 12f to 3f, 16f to 1f, 18f to 1f, 20f to 2f).forEach { (x, w) ->
            moveTo(x, 4f); horizontalLineToRelative(w); verticalLineToRelative(16f); horizontalLineToRelative(-w); close()
        }
    }
}