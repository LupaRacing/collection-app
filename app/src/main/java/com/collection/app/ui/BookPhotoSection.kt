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
import com.collection.app.AppViewModel
import com.collection.app.data.Section
import kotlinx.coroutines.launch
import java.io.File

/**
 * « Couverture » : chercher l'image sur Google Images (dans le navigateur), puis la choisir
 * dans la galerie. Elle remplace la couverture trouvée automatiquement, pour tout le groupe.
 */
@Composable
fun CoverChooser(vm: AppViewModel, section: Section, id: String, title: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val custom = vm.customCovers[id] != null

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        error = null
        scope.launch {
            if (!vm.saveCustomCover(section, id, uri)) error = "Impossible de lire cette image."
            busy = false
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
            Text(
                "Cherchez l'image, enregistrez-la sur le téléphone, puis choisissez-la dans la galerie.",
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = lib.inkSoft,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val border = BorderStroke(1.dp, lib.gold)
                val colors = ButtonDefaults.outlinedButtonColors(contentColor = lib.accent)
                OutlinedButton(
                    onClick = {
                        val q = Uri.encode("$title ${section.label} couverture")
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?tbm=isch&q=$q")))
                    },
                    border = border,
                    colors = colors,
                ) { Text("Google Images") }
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
