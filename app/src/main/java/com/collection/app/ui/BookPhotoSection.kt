package com.collection.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.collection.app.AppViewModel
import com.collection.app.data.Section
import kotlinx.coroutines.launch
import java.io.File

/**
 * « Couverture » : Google Images ouvert dans l'appli (appui long sur une image pour la prendre),
 * ou une image de la galerie. Elle remplace la couverture trouvée automatiquement, pour tout le groupe.
 */
@Composable
fun CoverChooser(vm: AppViewModel, section: Section, id: String, title: String) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    val custom = vm.customCovers[id] != null

    fun save(block: suspend () -> Boolean) {
        busy = true
        error = null
        scope.launch {
            if (!block()) error = "Impossible de récupérer cette image. Essayez-en une autre."
            busy = false
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) save { vm.saveCustomCover(section, id, uri) }
    }

    if (searching) {
        ImageSearchDialog(listOf(CoverTarget(id, title, coverQuery(title, section))), onDismiss = { searching = false }) { _, url ->
            save { vm.saveCustomCoverFromWeb(section, id, url) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Couverture", style = MaterialTheme.typography.titleMedium)
        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), color = lib.gold, strokeWidth = 2.dp)
                Text("  Enregistrement…", style = MaterialTheme.typography.bodySmall, color = lib.inkSoft)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val border = BorderStroke(1.dp, lib.gold)
                val colors = ButtonDefaults.outlinedButtonColors(contentColor = lib.accent)
                OutlinedButton(onClick = { searching = true }, border = border, colors = colors) { Text("Google Images") }
                OutlinedButton(
                    onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    border = border,
                    colors = colors,
                ) { Text("Choisir") }
            }
            if (custom) {
                TextButton(onClick = { vm.deleteCustomCover(id) }) {
                    Text("Revenir à la couverture automatique", color = lib.inkSoft)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

/** Un volume dont on cherche la couverture dans Google Images. */
data class CoverTarget(val id: String, val label: String, val query: String)

fun coverQuery(title: String, section: Section) = "$title ${section.label} couverture"

/**
 * Google Images en plein écran, dans l'appli, pour un ou plusieurs volumes à la suite.
 * Un appui long sur une image la prend (l'original si l'image a d'abord été agrandie,
 * sinon la vignette) et passe au volume suivant ; la fenêtre se ferme après le dernier.
 */
@Composable
fun ImageSearchDialog(targets: List<CoverTarget>, onDismiss: () -> Unit, onPick: (CoverTarget, String) -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    val target = targets.getOrNull(index)
    LaunchedEffect(target) { if (target == null) onDismiss() }
    if (target == null) return
    val many = targets.size > 1
    fun next() {
        index++
    }
    // Lu par l'écouteur d'appui long, créé une seule fois avec la WebView.
    val onLongPress by rememberUpdatedState { url: String -> onPick(target, url); next() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(lib.card)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (many) {
                        Text(
                            "${index + 1} / ${targets.size} · ${target.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = lib.ink,
                            maxLines = 1,
                        )
                    }
                    Text(
                        "Touchez une image pour l'agrandir, puis appui long dessus pour la prendre.",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = lib.inkSoft,
                    )
                }
                if (many) TextButton(onClick = ::next) { Text("Passer", color = lib.inkSoft) }
                TextButton(onClick = onDismiss) { Text("Fermer", color = lib.accent) }
            }
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true // Google Images ne marche pas sans
                        settings.domStorageEnabled = true
                        webViewClient = WebViewClient() // reste dans l'appli au lieu d'ouvrir le navigateur
                        setOnLongClickListener {
                            val hit = hitTestResult
                            val isImage = hit.type == WebView.HitTestResult.IMAGE_TYPE ||
                                hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                            val url = hit.extra
                            if (isImage && !url.isNullOrBlank()) {
                                onLongPress(url)
                                true
                            } else {
                                false
                            }
                        }
                    }
                },
                // Nouvelle recherche à chaque volume ; la WebView (et l'acceptation des cookies) est gardée.
                update = { web ->
                    if (web.tag != target.query) {
                        web.tag = target.query
                        web.loadUrl("https://www.google.com/search?tbm=isch&q=" + Uri.encode(target.query))
                    }
                },
                onRelease = { it.destroy() },
            )
        }
    }
}

/** « Notre exemplaire » : photo du livre possédé, prise avec l'appareil ou choisie dans la galerie. */
@Composable
fun BookPhotoSection(vm: AppViewModel, section: Section, id: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember(id) { mutableStateOf<AppViewModel.BookPhoto?>(null) }
    var loading by remember(id) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        photo = vm.loadPhoto(id)
        loading = false
    }

    fun upload(uri: Uri) {
        busy = true
        error = null
        scope.launch {
            val saved = vm.savePhoto(section, id, uri)
            if (saved != null) photo = saved else error = "Impossible de lire cette photo."
            busy = false
        }
    }

    // Fichier temporaire où l'appareil photo enregistre la prise de vue.
    val captureUri = remember {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(dir, "capture.jpg"))
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) upload(captureUri)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { upload(it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Notre exemplaire", style = MaterialTheme.typography.titleMedium)
        when {
            loading || busy -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), color = lib.gold, strokeWidth = 2.dp)
                Text(
                    if (busy) "  Enregistrement de la photo…" else "  Chargement…",
                    style = MaterialTheme.typography.bodySmall,
                    color = lib.inkSoft,
                )
            }
            photo != null -> {
                val p = photo!!
                Image(
                    bitmap = p.bitmap,
                    contentDescription = "Photo de notre exemplaire",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Text(
                    "Photo de ${p.by}" + (p.at?.let { " le ${formatDate(it)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = lib.inkSoft,
                )
            }
            else -> Text(
                "Pas encore de photo. Ajoutez celle de votre livre :",
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = lib.inkSoft,
            )
        }
        if (!loading && !busy) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val border = BorderStroke(1.dp, lib.gold)
                val colors = ButtonDefaults.outlinedButtonColors(contentColor = lib.accent)
                OutlinedButton(onClick = { takePicture.launch(captureUri) }, border = border, colors = colors) {
                    Text(if (photo == null) "Prendre" else "Reprendre")
                }
                OutlinedButton(
                    onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    border = border,
                    colors = colors,
                ) { Text("Galerie") }
            }
            if (photo != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Supprimer la photo", color = lib.inkSoft)
                }
            }
        }
        if (confirmDelete) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Supprimer pour tout le monde ?", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.deletePhoto(id); photo = null; confirmDelete = false }) {
                    Text("Oui", color = lib.accent)
                }
                TextButton(onClick = { confirmDelete = false }) { Text("Non", color = lib.inkSoft) }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
