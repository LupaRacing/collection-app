package com.collection.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.collection.app.AppViewModel
import com.collection.app.data.Section
import kotlinx.coroutines.launch

/** [metal] : onglet 2 €, avec une pièce argentée (courantes) ou dorée (commémoratives). */
private enum class Tab(val label: String, val icon: ImageVector?, val metal: Metal? = null) {
    DASHBOARD("Accueil", Icons.Default.Home),
    COURANTES("2 €", null, Metal.SILVER),
    COMMEMO("2 €", null, Metal.GOLD),
    BOOKS("Livres", OpenBookIcon),
    MISSING("À trouver", Icons.Default.Search),
}

private enum class Overlay { NONE, ACTIVITY, GROUP }

/** Ce qui est affiché à l'écran ; [depth] > 0 pour une page ouverte par-dessus une section. */
private data class ScreenKey(val tab: Int, val overlay: Overlay, val countryId: String?) {
    val depth get() = if (overlay != Overlay.NONE || countryId != null) 1 else 0
}

/** Élément dont la fiche est ouverte. */
data class OpenItem(val section: Section, val id: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var countryId by rememberSaveable { mutableStateOf<String?>(null) }
    var openItem by remember { mutableStateOf<OpenItem?>(null) }

    // À chaque ouverture (ou retour) de l'appli : récapitulatif des ajouts des autres.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppOpened() }
    val arrivals by vm.arrivals.collectAsState()

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            launch {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showSnackbar(msg.text, actionLabel = "Annuler", duration = SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed) msg.undo()
            }
        }
    }

    val currentTab = Tab.entries[tab]
    val goldLine = lib.gold
    val navInk = Color(0xFFE9DCC0).copy(alpha = 0.7f)
    val country = countryId?.let { id -> vm.catalog.countries.firstOrNull { it.id == id } }
    val showingCountry = overlay == Overlay.NONE && currentTab == Tab.COURANTES && country != null

    BackHandler(enabled = overlay != Overlay.NONE || showingCountry || tab != 0) {
        when {
            overlay != Overlay.NONE -> overlay = Overlay.NONE
            showingCountry -> countryId = null
            else -> tab = 0
        }
    }

    val title = when {
        overlay == Overlay.ACTIVITY -> "Activité du groupe"
        overlay == Overlay.GROUP -> "Le groupe"
        showingCountry -> country!!.name
        currentTab == Tab.DASHBOARD -> "Ma collection"
        currentTab == Tab.COURANTES -> "2 € courantes"
        currentTab == Tab.COMMEMO -> "2 € commémoratives"
        currentTab == Tab.BOOKS -> "Livres"
        else -> "Ce qu'il manque"
    }

    PaperBackground {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    titleContentColor = lib.ink,
                    navigationIconContentColor = lib.accent,
                    actionIconContentColor = lib.accent,
                ),
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                        Ornament(width = 110.dp)
                    }
                },
                navigationIcon = {
                    if (overlay != Overlay.NONE || showingCountry) {
                        IconButton(onClick = { if (overlay != Overlay.NONE) overlay = Overlay.NONE else countryId = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour")
                        }
                    }
                },
                actions = {
                    if (overlay == Overlay.NONE) {
                        IconButton(onClick = { overlay = Overlay.ACTIVITY }) { Icon(Icons.Default.Notifications, "Activité") }
                        IconButton(onClick = { overlay = Overlay.GROUP }) { Icon(Icons.Default.Person, "Le groupe") }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = lib.leatherDark,
                modifier = Modifier.drawBehind {
                    drawLine(goldLine, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 2.dp.toPx())
                },
            ) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = lib.goldBright,
                            selectedTextColor = lib.goldBright,
                            indicatorColor = lib.leather,
                            unselectedIconColor = navInk,
                            unselectedTextColor = navInk,
                        ),
                        selected = overlay == Overlay.NONE && tab == i,
                        onClick = {
                            if (tab == i && t == Tab.COURANTES) countryId = null
                            tab = i
                            overlay = Overlay.NONE
                        },
                        icon = {
                            if (t.metal != null) NavCoin(t.metal, selected = overlay == Overlay.NONE && tab == i)
                            else Icon(t.icon!!, null, Modifier.size(NavIconSize))
                        },
                        label = {
                            val metalColor = t.metal?.let {
                                if (overlay == Overlay.NONE && tab == i) it.light else it.mid.copy(alpha = 0.8f)
                            }
                            Text(
                                t.label,
                                maxLines = 1,
                                softWrap = false,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = metalColor ?: Color.Unspecified,
                            )
                        },
                    )
                }
            }
        },
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    data,
                    containerColor = lib.leatherDark,
                    contentColor = Color(0xFFF3E6C8),
                    actionColor = lib.goldBright,
                )
            }
        },
    ) { padding ->
        // Écran affiché : sert de clé aux transitions entre sections et pages.
        val screen = ScreenKey(tab, overlay, if (currentTab == Tab.COURANTES) country?.id else null)
        AnimatedContent(
            targetState = screen,
            modifier = Modifier.fillMaxSize().padding(padding),
            transitionSpec = {
                val forward = when {
                    targetState.depth != initialState.depth -> targetState.depth > initialState.depth
                    else -> targetState.tab > initialState.tab
                }
                val dir = if (forward) 1 else -1
                val spec = tween<IntOffset>(240, easing = FastOutSlowInEasing)
                (slideInHorizontally(spec) { it / 8 * dir } + fadeIn(tween(240)))
                    .togetherWith(slideOutHorizontally(spec) { -it / 8 * dir } + fadeOut(tween(160)))
            },
            label = "ecran",
        ) { s ->
            val c = s.countryId?.let { id -> vm.catalog.countries.firstOrNull { it.id == id } }
            Box(Modifier.fillMaxSize()) {
                when {
                    s.overlay == Overlay.ACTIVITY -> ActivityScreen(vm)
                    s.overlay == Overlay.GROUP -> GroupScreen(vm)
                    Tab.entries[s.tab] == Tab.DASHBOARD -> DashboardScreen(
                        vm,
                        onShowActivity = { overlay = Overlay.ACTIVITY },
                        onOpenSection = { section ->
                            if (section.isBooks) vm.booksSection = section
                            tab = when (section) {
                                Section.COURANTES -> Tab.COURANTES.ordinal
                                Section.COMMEMO -> Tab.COMMEMO.ordinal
                                else -> Tab.BOOKS.ordinal
                            }
                        },
                    )
                    Tab.entries[s.tab] == Tab.COURANTES ->
                        if (c != null) CountryScreen(vm, c, onOpen = { openItem = it })
                        else CourantesScreen(vm, onSelect = { countryId = it.id })
                    Tab.entries[s.tab] == Tab.COMMEMO -> CommemoScreen(vm, onOpen = { openItem = it })
                    Tab.entries[s.tab] == Tab.BOOKS -> BooksScreen(vm, onOpen = { openItem = it })
                    else -> MissingScreen(vm, onOpen = { openItem = it })
                }
            }
        }
    }

    }
    if (arrivals.isNotEmpty()) ArrivalsDialog(arrivals, onDismiss = vm::dismissArrivals)
    openItem?.let { ItemDialog(vm, it.section, it.id, onDismiss = { openItem = null }) }
    vm.pendingToggle?.let { (section, id) ->
        val owned = vm.item(section, id).owned
        androidx.compose.material3.AlertDialog(
            onDismissRequest = vm::cancelToggle,
            containerColor = lib.card,
            title = { Text(if (owned) "Retirer de la collection ?" else "Ajouter à la collection ?") },
            text = { Text(vm.catalog.label(section, id)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = vm::confirmToggle) {
                    Text(if (owned) "Retirer" else "Ajouter", color = lib.accent)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = vm::cancelToggle) { Text("Annuler", color = lib.inkSoft) }
            },
        )
    }
}
