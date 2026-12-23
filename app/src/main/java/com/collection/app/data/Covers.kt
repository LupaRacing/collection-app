package com.collection.app.data

import com.collection.app.BuildConfig
import com.collection.app.data.Wikidata.enc
import com.collection.app.data.Wikidata.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer

/**
 * Couvertures des volumes ajoutés, de la plus sûre à la moins sûre :
 *  1. par ISBN (celui de la BnF, ou retrouvé à la BnF par titre + auteur) : Open Library puis Google Books ;
 *  2. par titre : édition française sur Open Library, puis Google Books, puis toute édition Open Library.
 * Google Books n'est utilisé que si une clé est fournie (googleBooksKey dans local.properties).
 */
object Covers {
    fun openLibraryUrl(coverId: Long) = "https://covers.openlibrary.org/b/id/$coverId-M.jpg"

    /** Adresse de la couverture, ou "" si rien n'est trouvé. */
    suspend fun find(title: String, author: String, isbn: String = ""): String = withContext(Dispatchers.IO) {
        val isbns = if (isbn.isNotBlank()) listOf(isbn) else runCatching { Bnf.isbns(title, author) }.getOrDefault(emptyList())
        for (i in isbns) {
            openLibraryByIsbn(i).takeIf { it > 0 }?.let { return@withContext openLibraryUrl(it) }
            googleBooks("isbn:$i", null)?.let { return@withContext it }
        }
        // L'auteur indiqué par Wikidata est parfois faux : 2e essai sur le titre seul.
        val (id, french) = (if (author.isNotBlank()) openLibrary(title, author) else null)?.takeIf { it.first > 0 }
            ?: openLibrary(title, null)
        if (id > 0 && french) return@withContext openLibraryUrl(id)
        googleBooks("intitle:\"$title\"" + (author.split(' ').lastOrNull()?.let { " inauthor:$it" } ?: ""), title)
            ?.let { return@withContext it }
        if (id > 0) openLibraryUrl(id) else ""
    }

    /** Couverture de l'édition exacte ; 0 si Open Library ne connaît pas cet ISBN (réponse 404). */
    private fun openLibraryByIsbn(isbn: String): Long =
        runCatching { firstCover(json("https://openlibrary.org/isbn/$isbn.json")) }.getOrDefault(0L)

    /** (id de couverture, édition française ?) ; (0, false) si rien. */
    private fun openLibrary(title: String, author: String?): Pair<Long, Boolean> {
        val url = "https://openlibrary.org/search.json?limit=3&fields=key,title,cover_i&title=${enc(title)}" +
            (author?.let { "&author=${enc(it)}" } ?: "")
        val docs = json(url).getJSONArray("docs").objects()
        // Sans auteur, la recherche par titre est trop large : on exige le même titre.
        val works = if (author != null) docs else docs.filter { words(it.optString("title")) == words(title) }
        for (w in works) {
            val editions = json("https://openlibrary.org${w.getString("key")}/editions.json?limit=100")
                .getJSONArray("entries").objects()
            editions.firstOrNull { e ->
                firstCover(e) > 0 && e.optJSONArray("languages")?.objects()?.any { it.optString("key") == "/languages/fre" } == true
            }?.let { return firstCover(it) to true }
        }
        return (works.firstOrNull { it.optLong("cover_i") > 0 }?.optLong("cover_i") ?: 0L) to false
    }

    /**
     * Vignette Google Books pour la requête [q] ; si [title] est donné, le titre doit correspondre.
     * La clé est limitée à l'appli dans la console Google : on envoie donc son nom et son empreinte.
     */
    private fun googleBooks(q: String, title: String?): String? =
        googleBooksVolumes(q)
            .filter { title == null || words(it.optString("title")) == words(title) }
            .firstNotNullOfOrNull { it.optJSONObject("imageLinks")?.optString("thumbnail")?.takeIf { t -> t.isNotBlank() } }
            ?.replace("http://", "https://")?.replace("&edge=curl", "")

    /** Fiches « volumeInfo » de Google Books ; vide sans clé ou en cas d'erreur. */
    private fun googleBooksVolumes(q: String): List<JSONObject> {
        if (BuildConfig.GOOGLE_BOOKS_KEY.isBlank()) return emptyList()
        return runCatching {
            val conn = (URL("https://www.googleapis.com/books/v1/volumes?maxResults=5&q=${enc(q)}&key=${BuildConfig.GOOGLE_BOOKS_KEY}")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("X-Android-Package", "com.collection.app")
                setRequestProperty("X-Android-Cert", "9898FE188006D9C425049BFFEC59132E54F720CF")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return emptyList()
            val items = JSONObject(conn.inputStream.use { it.readBytes().decodeToString() }).optJSONArray("items") ?: return emptyList()
            items.objects().map { it.getJSONObject("volumeInfo") }
        }.getOrDefault(emptyList())
    }

    /**
     * Titre (et numéro si connu) du livre d'un code-barres : BnF d'abord (éditions françaises),
     * puis Google Books, puis Open Library. Null si personne ne le connaît.
     */
    suspend fun lookupIsbn(isbn13: String): Pair<String, Int?>? = withContext(Dispatchers.IO) {
        runCatching { Bnf.byIsbn(isbn13) }.getOrNull()
            ?: googleBooksVolumes("isbn:$isbn13").firstOrNull()?.optString("title")?.takeIf { it.isNotBlank() }?.let { it to null }
            ?: runCatching { json("https://openlibrary.org/isbn/$isbn13.json").optString("title") }.getOrNull()
                ?.takeIf { it.isNotBlank() }?.let { it to null }
    }

    private fun firstCover(edition: JSONObject) = edition.optJSONArray("covers")?.optLong(0) ?: 0L

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    internal fun words(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").lowercase()
        .replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.isNotBlank() }.toSet()
}
