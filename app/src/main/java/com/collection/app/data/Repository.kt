package com.collection.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/** Ce que le groupe possède pour un élément du catalogue. */
data class ItemState(
    val owned: Boolean = false,
    val doubles: Long = 0,
    val condition: String = "",
    val value: String = "",
    val note: String = "",
    val by: String = "",
    val at: Date? = null,
)

data class Activity(val id: String, val who: String, val text: String, val at: Date?)

data class Member(val uid: String, val name: String)

/**
 * Structure Firestore :
 *   collections/{code}                 nom, date de création
 *   collections/{code}/state/{section} { items: { idÉlément: { owned, doubles, ... } } }
 *   collections/{code}/members/{uid}   { name }
 *   collections/{code}/activity/{id}   { who, text, at }
 *
 * Un seul document d'état par section : l'appli ne lit que 4 documents pour tout charger,
 * ce qui reste très loin des quotas gratuits. Les écritures ne touchent qu'un champ
 * (fusion), donc deux personnes qui cochent en même temps ne s'écrasent pas.
 */
class Repository {
    companion object {
        const val SERIES = "series"
        const val EXTRAS = "extras"
    }

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun col(code: String) = db.collection("collections").document(code)

    suspend fun ensureSignedIn(): String {
        auth.currentUser?.let { return it.uid }
        return auth.signInAnonymously().await().user!!.uid
    }

    /** Crée une collection pré-remplie avec l'état de l'Excel et renvoie son code. */
    suspend fun createCollection(name: String, seed: Map<String, Map<String, Map<String, Any>>>): String {
        val uid = ensureSignedIn()
        var code: String
        do {
            code = randomCode()
        } while (col(code).get(Source.SERVER).await().exists())

        val ref = col(code)
        val batch = db.batch()
        batch.set(ref, mapOf("createdAt" to FieldValue.serverTimestamp(), "createdBy" to name))
        Section.entries.forEach { section ->
            batch.set(ref.collection("state").document(section.key), mapOf("items" to (seed[section.key] ?: emptyMap())))
        }
        batch.set(ref.collection("members").document(uid), mapOf("name" to name, "joinedAt" to FieldValue.serverTimestamp()))
        batch.set(ref.collection("activity").document(), activityData(name, "a créé la collection"))
        batch.commit().await()
        return code
    }

    /** Rejoint une collection existante. Renvoie false si le code n'existe pas. */
    suspend fun joinCollection(code: String, name: String): Boolean {
        val uid = ensureSignedIn()
        val ref = col(code)
        if (!ref.get(Source.SERVER).await().exists()) return false
        ref.collection("members").document(uid)
            .set(mapOf("name" to name, "joinedAt" to FieldValue.serverTimestamp())).await()
        ref.collection("activity").document().set(activityData(name, "a rejoint la collection"))
        return true
    }

    fun stateFlow(code: String): Flow<Map<String, Map<String, ItemState>>> = callbackFlow {
        val reg = col(code).collection("state").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            val result = snap.documents.associate { doc ->
                @Suppress("UNCHECKED_CAST")
                val items = doc.get("items") as? Map<String, Any?> ?: emptyMap()
                doc.id to items.mapNotNull { (id, raw) -> (raw as? Map<*, *>)?.let { id to parseItem(it) } }.toMap()
            }
            trySend(result)
        }
        awaitClose { reg.remove() }
    }

    /** Activité récente ; le booléen indique si elle vient du cache local (donc peut-être périmée). */
    fun activityFlow(code: String, limit: Long = 100): Flow<Pair<List<Activity>, Boolean>> = callbackFlow {
        val reg = col(code).collection("activity")
            .orderBy("at", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snap, _ ->
                if (snap == null) return@addSnapshotListener
                trySend(snap.documents.map { it.toActivity() } to snap.metadata.isFromCache)
            }
        awaitClose { reg.remove() }
    }

    /** Dernières activités lues sur le serveur (pour les notifications, appli fermée). */
    suspend fun recentActivity(code: String): List<Activity> =
        col(code).collection("activity").orderBy("at", Query.Direction.DESCENDING).limit(30)
            .get(com.google.firebase.firestore.Source.SERVER).await().documents.map { it.toActivity() }

    private fun com.google.firebase.firestore.DocumentSnapshot.toActivity() = Activity(
        id = id,
        who = getString("who") ?: "",
        text = getString("text") ?: "",
        at = getTimestamp("at", com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate(),
    )

    /** Nom donné à la collection par le groupe (vide tant que personne ne l'a choisi). */
    fun collectionNameFlow(code: String): Flow<String> = callbackFlow {
        val reg = col(code).addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            trySend(snap.getString("name") ?: "")
        }
        awaitClose { reg.remove() }
    }

    fun renameCollection(code: String, name: String, who: String) {
        col(code).set(mapOf("name" to name), SetOptions.merge())
        col(code).collection("activity").document()
            .set(activityData(who, if (name.isBlank()) "a effacé le nom de la collection" else "a renommé la collection « $name »"))
    }

    fun membersFlow(code: String): Flow<List<Member>> = callbackFlow {
        val reg = col(code).collection("members").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            trySend(snap.documents.map { Member(it.id, it.getString("name") ?: "") }.sortedBy { it.name.lowercase() })
        }
        awaitClose { reg.remove() }
    }

    /**
     * Coche ou décoche un élément. Les écritures ne sont pas attendues : hors ligne,
     * Firestore les garde en file et les envoie au retour du réseau.
     * Renvoie la référence de l'entrée d'activité créée, pour pouvoir l'annuler.
     */
    fun setOwned(code: String, section: Section, id: String, owned: Boolean, who: String, label: String?): DocumentReference? {
        val fields = mutableMapOf<String, Any>("owned" to owned)
        if (owned) {
            fields["by"] = who
            fields["at"] = FieldValue.serverTimestamp()
        }
        writeItem(code, section, id, fields)
        if (label == null) return null
        val act = col(code).collection("activity").document()
        act.set(activityData(who, if (owned) "a ajouté $label" else "a retiré $label"))
        return act
    }

    // --- Séries ajoutées par recherche : collections/{code}/series/{idWikidata} { title, books: [...] }

    fun seriesFlow(code: String): Flow<List<Series>> = callbackFlow {
        val reg = col(code).collection("series").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            // Sans « books » : reste d'une couverture écrite pendant qu'on retirait la série.
            trySend(snap.documents.filter { it.contains("books") }.map { doc ->
                Series(doc.id, doc.getString("title") ?: doc.id, parseBooks(doc))
            }.sortedBy { it.title.lowercase() })
        }
        awaitClose { reg.remove() }
    }

    // --- Volumes ajoutés à la main aux collections fixes : collections/{code}/extras/{section} { books, covers }

    fun extrasFlow(code: String): Flow<Map<String, List<Book>>> = callbackFlow {
        val reg = col(code).collection(EXTRAS).addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            trySend(snap.documents.associate { it.id to parseBooks(it) })
        }
        awaitClose { reg.remove() }
    }

    private fun parseBooks(doc: com.google.firebase.firestore.DocumentSnapshot): List<Book> {
        val covers = doc.get("covers") as? Map<*, *> ?: emptyMap<String, Any>()
        @Suppress("UNCHECKED_CAST")
        return (doc.get("books") as? List<Map<String, Any?>>).orEmpty().map {
            val id = it["id"] as? String ?: ""
            Book(
                id = id,
                num = (it["num"] as? Number)?.toInt(),
                title = it["title"] as? String ?: "",
                year = (it["year"] as? Number)?.toInt(),
                type = "",
                hero = "",
                author = it["author"] as? String ?: "",
                isbn = it["isbn"] as? String ?: "",
                cover = when (val c = covers[id]) {
                    is String -> c
                    // Avant la 2.5 : id Open Library ; 0 (introuvable) est recherché à nouveau avec les nouvelles sources.
                    is Number -> c.toLong().takeIf { it > 0 }?.let { Covers.openLibraryUrl(it) }
                    else -> null
                },
            )
        }
    }

    fun addSeries(code: String, series: Series, who: String) {
        col(code).collection("series").document(series.id).set(
            mapOf(
                "title" to series.title,
                "books" to series.books.map(::bookData),
                "by" to who,
                "at" to FieldValue.serverTimestamp(),
            ),
        )
        col(code).collection("activity").document()
            .set(activityData(who, "a ajouté la collection « ${series.title} » (${series.books.size} volumes)"))
    }

    private fun bookData(b: Book) =
        mapOf("id" to b.id, "num" to b.num, "title" to b.title, "year" to b.year, "author" to b.author, "isbn" to b.isbn)

    /**
     * Remplace la liste des volumes (volume retiré ou ajouté à la main) d'une série
     * ([folder] = [SERIES]) ou des ajouts d'une collection fixe ([folder] = [EXTRAS]).
     */
    fun setBooks(code: String, folder: String, docId: String, books: List<Book>, who: String, activity: String) {
        col(code).collection(folder).document(docId).set(mapOf("books" to books.map(::bookData)), SetOptions.merge())
        col(code).collection("activity").document().set(activityData(who, activity))
    }

    /** Couverture trouvée pour un volume (champ à part : n'écrase jamais la liste des volumes). */
    fun setCover(code: String, folder: String, docId: String, bookId: String, cover: String) {
        col(code).collection(folder).document(docId)
            .set(mapOf("covers" to mapOf(bookId to cover)), SetOptions.merge())
    }

    /** Retire la série et ce qui y était coché. */
    fun removeSeries(code: String, series: Series, who: String) {
        val batch = db.batch()
        batch.delete(col(code).collection("series").document(series.id))
        batch.delete(col(code).collection("state").document(series.section.key))
        batch.commit()
        series.books.forEach { deletePhoto(code, it.id) }
        col(code).collection("activity").document()
            .set(activityData(who, "a retiré la collection « ${series.title} »"))
    }

    // --- Couvertures choisies à la main : collections/{code}/covers/{idLivre} { data },
    //     plus un index léger dans le document principal (customCovers.{idLivre} = date)
    //     pour savoir lesquelles existent sans télécharger les images.

    fun customCoversFlow(code: String): Flow<Map<String, Long>> = callbackFlow {
        val reg = col(code).addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            val m = snap.get("customCovers") as? Map<*, *> ?: emptyMap<String, Any>()
            trySend(m.mapNotNull { (k, v) -> (k as? String)?.let { id -> (v as? Number)?.let { id to it.toLong() } } }.toMap())
        }
        awaitClose { reg.remove() }
    }

    suspend fun loadCustomCover(code: String, id: String): ByteArray? =
        col(code).collection("covers").document(id).get().await().getBlob("data")?.toBytes()

    fun saveCustomCover(code: String, id: String, bytes: ByteArray, who: String, label: String) {
        col(code).collection("covers").document(id)
            .set(mapOf("data" to com.google.firebase.firestore.Blob.fromBytes(bytes), "by" to who, "at" to FieldValue.serverTimestamp()))
        col(code).set(mapOf("customCovers" to mapOf(id to System.currentTimeMillis())), SetOptions.merge())
        col(code).collection("activity").document().set(activityData(who, "a choisi la couverture de $label"))
    }

    fun deleteCustomCover(code: String, id: String) {
        col(code).collection("covers").document(id).delete()
        col(code).update(com.google.firebase.firestore.FieldPath.of("customCovers", id), FieldValue.delete())
    }

    // --- Photos de nos exemplaires (livres), une entrée par livre : collections/{code}/photos/{id}

    data class StoredPhoto(val bytes: ByteArray, val by: String, val at: Date?)

    /** Lit la photo (serveur, ou cache du téléphone hors ligne). */
    suspend fun loadPhoto(code: String, id: String): StoredPhoto? {
        val doc = col(code).collection("photos").document(id).get().await()
        val blob = doc.getBlob("data") ?: return null
        return StoredPhoto(blob.toBytes(), doc.getString("by") ?: "", doc.getTimestamp("at")?.toDate())
    }

    fun savePhoto(code: String, id: String, bytes: ByteArray, who: String, label: String) {
        col(code).collection("photos").document(id).set(
            mapOf(
                "data" to com.google.firebase.firestore.Blob.fromBytes(bytes),
                "by" to who,
                "at" to FieldValue.serverTimestamp(),
            ),
        )
        col(code).collection("activity").document().set(activityData(who, "a ajouté une photo de $label"))
    }

    fun deletePhoto(code: String, id: String) {
        col(code).collection("photos").document(id).delete()
    }

    fun deleteActivity(ref: DocumentReference) {
        ref.delete()
    }

    fun changeDoubles(code: String, section: Section, id: String, delta: Long) {
        writeItem(code, section, id, mapOf("doubles" to FieldValue.increment(delta)))
    }

    fun setText(code: String, section: Section, id: String, field: String, value: String) {
        writeItem(code, section, id, mapOf(field to value))
    }

    private fun writeItem(code: String, section: Section, id: String, fields: Map<String, Any>) {
        col(code).collection("state").document(section.key)
            .set(mapOf("items" to mapOf(id to fields)), SetOptions.merge())
    }

    private fun activityData(who: String, text: String) =
        mapOf("who" to who, "text" to text, "at" to FieldValue.serverTimestamp())

    private fun parseItem(m: Map<*, *>) = ItemState(
        owned = m["owned"] as? Boolean ?: false,
        doubles = ((m["doubles"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0),
        condition = m["condition"] as? String ?: "",
        value = m["value"]?.toString() ?: "",
        note = m["note"]?.toString() ?: "",
        by = m["by"] as? String ?: "",
        at = (m["at"] as? com.google.firebase.Timestamp)?.toDate(),
    )

    private fun randomCode(): String {
        // Sans 0/O, 1/I/L : pas de confusion en recopiant le code.
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet.random() }.joinToString("")
    }
}
