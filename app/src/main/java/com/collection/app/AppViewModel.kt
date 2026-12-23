package com.collection.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.collection.app.data.Activity
import com.collection.app.data.Catalog
import com.collection.app.data.ItemState
import com.collection.app.data.Member
import com.collection.app.data.Repository
import com.collection.app.data.Section
import com.collection.app.data.Series
import com.collection.app.data.Covers
import com.collection.app.data.Book
import com.collection.app.data.Isbn
import com.collection.app.data.volumeOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.collection.app.data.PhotoTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/** Message affiché en bas de l'écran après une action, avec possibilité d'annuler. */
data class UndoMessage(val text: String, val undo: () -> Unit)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val catalog = Catalog.load(app)
    private val repo = Repository()
    private val prefs = app.getSharedPreferences("collection", Context.MODE_PRIVATE)

    var userName by mutableStateOf(prefs.getString("name", "") ?: "")
        private set
    var code by mutableStateOf(prefs.getString("code", null))
        private set

    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    private val _state = MutableStateFlow<Map<String, Map<String, ItemState>>>(emptyMap())
    val state: StateFlow<Map<String, Map<String, ItemState>>> = _state

    private val _activity = MutableStateFlow<List<Activity>>(emptyList())
    val activity: StateFlow<List<Activity>> = _activity

    private val _collectionName = MutableStateFlow("")
    /** Nom de la collection choisi dans « Le groupe » ; vide = nom par défaut. */
    val collectionName: StateFlow<String> = _collectionName

    fun renameCollection(name: String) {
        val c = code ?: return
        val clean = name.trim().take(40)
        if (clean == _collectionName.value) return
        _collectionName.value = clean
        repo.renameCollection(c, clean, userName)
    }

    private val _members = MutableStateFlow<List<Member>>(emptyList())
    val members: StateFlow<List<Member>> = _members

    private val _messages = MutableSharedFlow<UndoMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<UndoMessage> = _messages

    private var listeners: List<Job> = emptyList()

    // --- Nouveautés depuis la dernière visite (fenêtre affichée à l'ouverture)

    private val _arrivals = MutableStateFlow<List<Activity>>(emptyList())
    /** Ajouts faits par les autres depuis la dernière ouverture ; vide = pas de fenêtre. */
    val arrivals: StateFlow<List<Activity>> = _arrivals

    private var activityFromCache = true
    private var arrivalCheckPending = false

    private fun lastSeenKey() = "lastSeen_$code"

    /** À appeler à chaque ouverture (ou retour) de l'appli. */
    fun onAppOpened() {
        arrivalCheckPending = true
        checkArrivals()
    }

    /**
     * Compare l'activité aux données de la dernière visite, mais seulement une fois
     * qu'elle est à jour depuis le serveur (pas sur le cache du téléphone).
     */
    private fun checkArrivals() {
        if (!arrivalCheckPending || activityFromCache || code == null) return
        arrivalCheckPending = false
        val lastSeen = prefs.getLong(lastSeenKey(), -1L)
        if (lastSeen < 0) {
            // Première ouverture sur ce téléphone : on ne montre pas tout l'historique.
            markSeen()
            return
        }
        val fresh = _activity.value.filter {
            it.who != userName && it.text.startsWith("a ajouté") && (it.at?.time ?: 0L) > lastSeen
        }
        if (fresh.isEmpty()) markSeen() else _arrivals.value = fresh
    }

    fun dismissArrivals() {
        _arrivals.value = emptyList()
        markSeen()
    }

    private fun markSeen() {
        val latest = _activity.value.mapNotNull { it.at?.time }.maxOrNull() ?: System.currentTimeMillis()
        prefs.edit().putLong(lastSeenKey(), maxOf(latest, prefs.getLong(lastSeenKey(), 0L))).apply()
    }

    private fun startListening(code: String) {
        listeners.forEach { it.cancel() }
        _state.value = emptyMap()
        _activity.value = emptyList()
        activityFromCache = true
        _arrivals.value = emptyList()
        _members.value = emptyList()
        catalog.series = emptyList()
        catalog.extras = emptyMap()
        customCovers = emptyMap()
        coverJob?.cancel()
        listeners = listOf(
            viewModelScope.launch {
                runCatching { repo.ensureSignedIn() }
                launch { repo.stateFlow(code).collect { _state.value = it } }
                launch {
                    repo.activityFlow(code).collect { (list, fromCache) ->
                        _activity.value = list
                        activityFromCache = fromCache
                        checkArrivals()
                        // En direct tant que l'appli tourne (même en arrière-plan).
                        if (!fromCache) AddNotifications.check(getApplication(), code, userName, list)
                    }
                }
                launch { repo.membersFlow(code).collect { _members.value = it } }
                launch { repo.collectionNameFlow(code).collect { _collectionName.value = it } }
                launch { repo.customCoversFlow(code).collect { customCovers = it } }
                launch {
                    repo.seriesFlow(code).collect {
                        catalog.series = it
                        findMissingCovers(code)
                    }
                }
                launch {
                    repo.extrasFlow(code).collect {
                        catalog.extras = it
                        findMissingCovers(code)
                    }
                }
            },
        )
    }

    private fun saveSession(name: String, newCode: String) {
        prefs.edit().putString("name", name).putString("code", newCode).apply()
        userName = name
        code = newCode
        startListening(newCode)
    }

    fun createCollection(name: String) = runSetup {
        val newCode = repo.createCollection(name.trim(), Catalog.seed(getApplication()))
        saveSession(name.trim(), newCode)
    }

    fun joinCollection(name: String, rawCode: String) = runSetup {
        val c = rawCode.trim().uppercase()
        if (repo.joinCollection(c, name.trim())) saveSession(name.trim(), c)
        else error = "Aucune collection ne correspond au code « $c »."
    }

    private fun runSetup(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                error = "Connexion impossible. Vérifie ta connexion internet et réessaie.\n(${e.message})"
            } finally {
                busy = false
            }
        }
    }

    fun leaveCollection() {
        listeners.forEach { it.cancel() }
        listeners = emptyList()
        prefs.edit().remove("code").apply()
        code = null
    }

    // --- Lecture de l'état

    fun item(section: Section, id: String): ItemState =
        _state.value[section.key]?.get(id) ?: ItemState()

    fun ownedCount(state: Map<String, Map<String, ItemState>>, section: Section): Int {
        val s = state[section.key] ?: return 0
        return catalog.ids(section).count { s[it]?.owned == true }
    }

    // --- Actions

    // --- Séries ajoutées par recherche

    /** Rayon affiché dans l'onglet Livres (choisi depuis l'étagère de l'accueil). */
    var booksSection by mutableStateOf(Section.BECASSINE)

    /**
     * Volume d'une collection qui correspond au code-barres scanné : par ISBN, sinon par le titre
     * trouvé en ligne. Renvoie aussi ce titre, pour le message quand le livre n'est dans aucune collection.
     */
    suspend fun findByIsbn(barcode: String): Pair<Pair<Section, Book>?, String?> {
        val isbn = Isbn.to13(barcode) ?: return null to null
        val books = catalog.sections.filter { it.isBooks }.flatMap { s -> catalog.books(s).map { s to it } }
        books.firstOrNull { Isbn.to13(it.second.isbn) == isbn }?.let { return it to it.second.title }
        val (title, num) = Covers.lookupIsbn(isbn) ?: return null to null
        return Isbn.match(title, num, books) to title
    }

    /** Ce qui manque dans [sections], en texte à envoyer (SMS, WhatsApp…). */
    fun missingText(sections: List<Section>): String {
        val state = state.value
        val blocks = sections.map { s ->
            val owned = state[s.key].orEmpty()
            val lines = when (s) {
                Section.COURANTES -> catalog.countries.mapNotNull { c ->
                    val years = catalog.courantesYears(c).filter { owned[catalog.courantesId(c, it)]?.owned != true }
                    if (years.isEmpty()) null else "${c.name} : ${years.joinToString(", ")}"
                }
                Section.COMMEMO -> catalog.commemos.filter { owned[it.id]?.owned != true }.map { "${it.country} ${it.year} – ${it.theme}" }
                else -> catalog.books(s).filter { owned[it.id]?.owned != true }.map { (it.num?.let { n -> "$n. " } ?: "") + it.title }
            }
            val n = catalog.ids(s).size - ownedCount(state, s)
            "📚 ${s.label}" + if (lines.isEmpty()) "\nComplet !" else " ($n manquant${if (n > 1) "s" else ""})\n" + lines.joinToString("\n") { "• $it" }
        }
        return "Ce qu'il me manque :\n\n" + blocks.joinToString("\n\n")
    }

    fun addSeries(series: Series) {
        val c = code ?: return
        repo.addSeries(c, series, userName) // le listener Firestore la renvoie aussitôt (écriture locale)
        booksSection = series.section
    }

    private var coverJob: Job? = null

    /** Vrai pendant la recherche automatique : le mode « Compléter » attend qu'elle ait fini. */
    var searchingCovers by mutableStateOf(false)
        private set

    /**
     * Cherche en arrière-plan les couvertures pas encore cherchées et les enregistre pour tout
     * le groupe. Hors ligne, s'arrête et reprendra à la prochaine mise à jour des séries.
     */
    private fun findMissingCovers(code: String) {
        if (coverJob?.isActive == true) return
        coverJob = viewModelScope.launch {
            searchingCovers = true
            try { searchCovers(code) } finally { searchingCovers = false }
        }
    }

    private suspend fun searchCovers(code: String) {
            val tried = mutableSetOf<String>()
            while (this@AppViewModel.code == code) {
                val docs = catalog.series.map { Triple(Repository.SERIES, it.id, it.books) } +
                    catalog.extras.map { (key, books) -> Triple(Repository.EXTRAS, key, books) }
                val (folder, docId, book) = docs.firstNotNullOfOrNull { (folder, docId, books) ->
                    books.firstOrNull { it.cover == null && it.id !in tried }?.let { Triple(folder, docId, it) }
                } ?: break
                tried += book.id
                val cover = try {
                    Covers.find(book.title, book.author, book.isbn)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    break
                }
                // La série a pu être retirée entre-temps : ne pas recréer son document.
                if (folder == Repository.EXTRAS || catalog.series.any { it.id == docId }) repo.setCover(code, folder, docId, book.id, cover)
                delay(300) // rester discret avec Open Library
            }
    }

    // --- Couvertures choisies à la main (prioritaires sur celles trouvées automatiquement)

    /** idLivre -> date du choix ; la date sert de clé de cache (nouvelle image = nouvelle date). */
    var customCovers by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    suspend fun loadCustomCover(id: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val c = code ?: return@withContext null
        runCatching { repo.loadCustomCover(c, id) }.getOrNull()
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }

    /** Renvoie false si l'image est illisible. */
    suspend fun saveCustomCover(section: Section, id: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val c = code ?: return@withContext false
        val bytes = runCatching { PhotoTools.compress(getApplication(), uri, maxSide = 600) }.getOrNull() ?: return@withContext false
        repo.saveCustomCover(c, id, bytes, userName, catalog.label(section, id))
        true
    }

    /** Image touchée dans Google Images (voir [PhotoTools.fetch]) ; false si illisible. */
    suspend fun saveCustomCoverFromWeb(section: Section, id: String, url: String): Boolean {
        val uri = withContext(Dispatchers.IO) { PhotoTools.fetch(getApplication(), url) } ?: return false
        return saveCustomCover(section, id, uri)
    }

    // PhotoTools.fetch écrit toujours le même fichier : une image à la fois.
    private val webSaves = kotlinx.coroutines.sync.Mutex()

    /** Mode « Compléter » : enregistre sans bloquer l'écran, prévient seulement en cas d'échec. */
    fun saveCoverInBackground(section: Section, id: String, url: String) {
        viewModelScope.launch {
            val ok = webSaves.withLock { saveCustomCoverFromWeb(section, id, url) }
            if (!ok) android.widget.Toast.makeText(getApplication(), "Image illisible pour « ${catalog.label(section, id)} »", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun deleteCustomCover(id: String) {
        val c = code ?: return
        repo.deleteCustomCover(c, id)
    }

    fun seriesOf(section: Section) = catalog.series.firstOrNull { it.section == section }

    /**
     * Volumes modifiables d'une collection : toute la série ajoutée par recherche, ou seulement
     * les ajouts à la main d'une collection fixe (ses volumes embarqués ne se retirent pas).
     * (dossier Firestore, document, volumes) ; null pour les pièces.
     */
    private fun editable(section: Section): Triple<String, String, List<Book>>? = when {
        seriesOf(section) != null -> seriesOf(section)!!.let { Triple(Repository.SERIES, it.id, it.books) }
        section.isBooks -> Triple(Repository.EXTRAS, section.key, catalog.extras[section.key].orEmpty())
        else -> null
    }

    fun canRemoveVolume(section: Section, id: String) = editable(section)?.third?.any { it.id == id } == true

    fun removeVolume(section: Section, id: String) {
        val c = code ?: return
        val (folder, docId, books) = editable(section) ?: return
        if (books.none { it.id == id }) return
        val title = catalog.label(section, id)
        repo.setBooks(c, folder, docId, books.filter { it.id != id }, userName, "a retiré « $title » de ${section.label}")
        repo.deletePhoto(c, id)
    }

    fun addVolume(section: Section, title: String, num: Int?, year: Int?) {
        val c = code ?: return
        val (folder, docId, books) = editable(section) ?: return
        val author = catalog.books(section).firstOrNull { it.author.isNotBlank() }?.author
            ?: if (section == Section.AGATHA) "Agatha Christie" else ""
        val book = Book(
            id = "m${System.currentTimeMillis()}",
            num = num,
            title = title.trim(),
            year = year,
            type = "",
            hero = "",
            author = author, // aide à trouver la couverture
        )
        repo.setBooks(c, folder, docId, (books + book).sortedWith(volumeOrder), userName, "a ajouté le volume « ${book.title} » à ${section.label}")
    }

    fun removeSeries(series: Series) {
        val c = code ?: return
        repo.removeSeries(c, series, userName)
        booksSection = Section.BECASSINE
    }

    /** Coche/décoche en attente de confirmation : évite les erreurs en faisant défiler. */
    var pendingToggle by mutableStateOf<Pair<Section, String>?>(null)
        private set

    fun toggle(section: Section, id: String) {
        if (code != null) pendingToggle = section to id
    }

    fun cancelToggle() {
        pendingToggle = null
    }

    fun confirmToggle() {
        val (section, id) = pendingToggle ?: return
        pendingToggle = null
        val c = code ?: return
        val wasOwned = item(section, id).owned
        val label = catalog.label(section, id)
        val act = repo.setOwned(c, section, id, !wasOwned, userName, label)
        _messages.tryEmit(
            UndoMessage(if (wasOwned) "$label retiré" else "$label ajouté") {
                repo.setOwned(c, section, id, wasOwned, userName, null)
                act?.let { repo.deleteActivity(it) }
            },
        )
    }

    // --- Photos des livres

    data class BookPhoto(val bitmap: ImageBitmap, val by: String, val at: java.util.Date?)

    suspend fun loadPhoto(id: String): BookPhoto? = withContext(Dispatchers.IO) {
        val c = code ?: return@withContext null
        runCatching { repo.loadPhoto(c, id) }.getOrNull()?.let { p ->
            BitmapFactory.decodeByteArray(p.bytes, 0, p.bytes.size)?.let { BookPhoto(it.asImageBitmap(), p.by, p.at) }
        }
    }

    /** Compresse et enregistre la photo ; renvoie de quoi l'afficher tout de suite (même hors ligne). */
    suspend fun savePhoto(section: Section, id: String, uri: Uri): BookPhoto? = withContext(Dispatchers.IO) {
        val c = code ?: return@withContext null
        val bytes = runCatching { PhotoTools.compress(getApplication(), uri) }.getOrNull() ?: return@withContext null
        repo.savePhoto(c, id, bytes, userName, catalog.label(section, id))
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { BookPhoto(it.asImageBitmap(), userName, java.util.Date()) }
    }

    fun deletePhoto(id: String) {
        val c = code ?: return
        repo.deletePhoto(c, id)
    }

    fun changeDoubles(section: Section, id: String, delta: Long) {
        val c = code ?: return
        if (delta < 0 && item(section, id).doubles <= 0) return
        repo.changeDoubles(c, section, id, delta)
    }

    fun setText(section: Section, id: String, field: String, value: String) {
        val c = code ?: return
        repo.setText(c, section, id, field, value.trim())
    }

    // En dernier : startListening touche des propriétés déclarées partout dans la classe, qui ne
    // sont initialisées qu'une fois leur ligne atteinte (sinon plantage au démarrage, cf. 2.1).
    init {
        code?.let { startListening(it) }
    }
}
