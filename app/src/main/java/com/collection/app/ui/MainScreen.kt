package com.collection.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

private enum class Tab(val label: String, val icon: ImageVector) {
    DASHBOARD("Accueil", Icons.Default.Home),
    COURANTES("2 €", Icons.Default.Star),
    COMMEMO("Commémo", Icons.Default.DateRange),
    BOOKS("Livres", Icons.AutoMirrored.Filled.List),
    MISSING("À trouver", Icons.Default.Search),
}

private enum class Overlay { NONE, ACTIVITY, GROUP }

/** Élément dont la fiche est ouverte. */
data class OpenItem(val section: Section, val id: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var countryId by rememberSaveable { mutableStateOf<String?>(null) }
    var openItem by remember { mutableStateOf<OpenItem?>(null) }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = overlay == Overlay.NONE && tab == i,
                        onClick = {
                            if (tab == i && t == Tab.COURANTES) countryId = null
                            tab = i
                            overlay = Overlay.NONE
                        },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label, maxLines = 1) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                overlay == Overlay.ACTIVITY -> ActivityScreen(vm)
                overlay == Overlay.GROUP -> GroupScreen(vm)
                currentTab == Tab.DASHBOARD -> DashboardScreen(vm, onShowActivity = { overlay = Overlay.ACTIVITY })
                currentTab == Tab.COURANTES ->
                    if (country != null) CountryScreen(vm, country, onOpen = { openItem = it })
                    else CourantesScreen(vm, onSelect = { countryId = it.id })
                currentTab == Tab.COMMEMO -> CommemoScreen(vm, onOpen = { openItem = it })
                currentTab == Tab.BOOKS -> BooksScreen(vm, onOpen = { openItem = it })
                else -> MissingScreen(vm, onOpen = { openItem = it })
            }
        }
    }

    openItem?.let { ItemDialog(vm, it.section, it.id, onDismiss = { openItem = null }) }
}
