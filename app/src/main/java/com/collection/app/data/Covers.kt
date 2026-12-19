package com.collection.app.data

import com.collection.app.data.Wikidata.enc
import com.collection.app.data.Wikidata.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Couvertures des séries ajoutées, depuis Open Library (gratuit, sans compte). */
object Covers {
    fun url(coverId: Long) = "https://covers.openlibrary.org/b/id/$coverId-M.jpg"

    /**
     * Id de couverture d'un volume : une édition française de préférence (sinon la couverture
     * de l'œuvre, parfois étrangère) ; 0 si rien n'est trouvé.
     */
    suspend fun find(title: String, author: String, isbn: String = ""): Long = withContext(Dispatchers.IO) {
        byIsbn(isbn).takeIf { it > 0 }
            // L'auteur indiqué par Wikidata est parfois faux : 2e essai sur le titre seul.
            ?: (if (author.isNotBlank()) search(title, author) else 0L).takeIf { it > 0 }
            ?: search(title, null)
    }

    /** Couverture de l'édition exacte ; 0 si Open Library ne connaît pas cet ISBN (réponse 404). */
    private fun byIsbn(isbn: String): Long {
        if (isbn.isBlank()) return 0L
        return runCatching { firstCover(json("https://openlibrary.org/isbn/$isbn.json")) }.getOrDefault(0L)
    }

    private fun search(title: String, author: String?): Long {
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
            }?.let { return firstCover(it) }
        }
        return works.firstOrNull { it.optLong("cover_i") > 0 }?.optLong("cover_i") ?: 0L
    }

    private fun firstCover(edition: JSONObject) = edition.optJSONArray("covers")?.optLong(0) ?: 0L

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    internal fun words(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").lowercase()
        .replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.isNotBlank() }.toSet()
}
