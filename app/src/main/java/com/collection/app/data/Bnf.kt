package com.collection.app.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

/**
 * Catalogue de la BnF (tout ce qui est publié en France), en secours de Wikidata pour les
 * séries peu connues (Aggie, L'Espiègle Lili…). Chaque notice est une édition qui indique sa
 * série (UNIMARC 461 : id, titre, numéro) : on regroupe les notices par série.
 */
object Bnf {
    private const val PAGE = 100
    // shortcut: pour un mot très courant (« lili » : 1 500 notices) on n'en lit que 500 ; affiner la recherche sinon.
    private const val MAX_RECORDS = 500

    internal class Record(
        val id: String,
        val title: String,
        val year: Int?,
        val author: String,
        val seriesId: String,
        val seriesTitle: String,
        val num: Int?,
        val isbn: String,
    )

    /** Séries dont des volumes ont [query] dans leur titre, avec leurs volumes (sans doublons d'éditions). */
    suspend fun search(query: String): List<Wikidata.Found> = withContext(Dispatchers.IO) {
        val cql = "bib.title all \"${query.replace("\"", " ")}\" and bib.doctype any \"a\""
        val records = mutableListOf<Record>()
        var start = 1
        while (start <= MAX_RECORDS) {
            val (page, total) = fetch(cql, start)
            records += page
            start += PAGE
            if (start > total) break
        }
        records.filter { it.seriesId.isNotEmpty() }.groupBy { it.seriesId }.map { (seriesId, recs) ->
            val books = volumes(recs)
            Wikidata.Found(
                id = "bnf$seriesId",
                title = recs.first().seriesTitle,
                description = "Catalogue BnF · " + books.take(3).joinToString(", ") { it.title },
                count = books.size,
                volumes = books,
            )
        }.sortedByDescending { it.count }.take(8)
    }

    /**
     * ISBN des éditions françaises d'un livre (les plus récentes d'abord), pour trouver sa
     * couverture quand Wikidata n'en donne pas. Titre exact exigé ; auteur filtré par son nom.
     */
    fun isbns(title: String, author: String): List<String> {
        val lastName = author.split(' ').lastOrNull { it.length > 1 }.orEmpty()
        val cql = "bib.title all \"${title.replace("\"", " ")}\" and bib.doctype any \"a\"" +
            if (lastName.isNotEmpty()) " and bib.author all \"${lastName.replace("\"", " ")}\"" else ""
        val wanted = Covers.words(title)
        return fetch(cql, 1, pageSize = 20).first
            .filter { it.isbn.length >= 10 && Covers.words(it.title) == wanted }
            .sortedByDescending { it.year ?: 0 }
            .map { it.isbn }.distinct().take(3)
    }

    /** Titre et numéro du livre au code-barres scanné (notice cherchée en ISBN-13 et ISBN-10). */
    fun byIsbn(isbn13: String): Pair<String, Int?>? {
        val cql = listOfNotNull(isbn13, Isbn.to10(isbn13)).joinToString(" or ") { "bib.isbn adj \"$it\"" }
        return fetch(cql, 1, pageSize = 3).first.firstOrNull()?.let { it.title to it.num }
    }

    /** Une édition par titre : celle qui a un numéro, sinon la plus ancienne ; ISBN de la plus récente qui en a un. */
    private fun volumes(recs: List<Record>): List<Book> =
        recs.groupBy { Covers.words(it.title) }.values
            .map { same ->
                val r = same.sortedWith(compareBy<Record>({ it.num == null }, { it.year ?: Int.MAX_VALUE })).first()
                val isbn = same.filter { it.isbn.length >= 10 }.maxByOrNull { it.year ?: 0 }?.isbn.orEmpty()
                Book(id = "bnf${r.id}", num = r.num, title = r.title, year = r.year, type = "", hero = "", author = r.author, isbn = isbn)
            }
            .sortedWith(volumeOrder)

    private fun fetch(cql: String, start: Int, pageSize: Int = PAGE): Pair<List<Record>, Int> {
        val url = "https://catalogue.bnf.fr/api/SRU?version=1.2&operation=searchRetrieve&recordSchema=unimarcXchange" +
            "&maximumRecords=$pageSize&startRecord=$start&query=${Wikidata.enc(cql)}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "CollectionApp (https://github.com/LupaRacing/collection-app-releases)")
        }
        if (conn.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${conn.responseCode}")
        return conn.inputStream.use { parse(it) }
    }

    /** Lit les notices UNIMARC : 001 (id), 200$a (titre), 210$d (date), 700 (auteur), 461 (série). */
    internal fun parse(input: java.io.InputStream): Pair<List<Record>, Int> {
        val p = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(input, "UTF-8")
        }
        val out = mutableListOf<Record>()
        var total = 0
        var fields = mutableMapOf<String, String>() // "001", "200a", "461t"… : première valeur seulement
        var tag = ""
        var code = ""
        // Noms avec préfixe (espaces de noms non traités) : la réponse SRU a aussi des <srw:record>.
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "mxc:record" -> fields = mutableMapOf()
                    "mxc:controlfield", "mxc:datafield" -> tag = p.getAttributeValue(null, "tag") ?: ""
                    "mxc:subfield" -> code = p.getAttributeValue(null, "code") ?: ""
                    "srw:numberOfRecords" -> total = p.nextText().trim().toIntOrNull() ?: 0
                }
                XmlPullParser.TEXT -> {
                    val key = if (tag == "001") "001" else "$tag$code"
                    if (tag.isNotEmpty() && (tag == "001" || code.isNotEmpty()) && key !in fields) fields[key] = p.text.trim()
                }
                XmlPullParser.END_TAG -> when (p.name) {
                    "mxc:subfield" -> code = ""
                    "mxc:controlfield", "mxc:datafield" -> tag = ""
                    "mxc:record" -> fields.toRecord()?.let { out += it }
                }
            }
        }
        return out to total
    }

    private fun Map<String, String>.toRecord(): Record? {
        val seriesId = this["4610"].orEmpty() // vide : notice hors série
        val title = this["200a"] ?: return null
        return Record(
            id = this["001"]?.filter { it.isLetterOrDigit() } ?: title.hashCode().toString(),
            title = title,
            year = this["210d"]?.let { Regex("\\d{4}").find(it)?.value?.toInt() },
            author = listOfNotNull(this["700b"], this["700a"]).joinToString(" "),
            seriesId = seriesId,
            seriesTitle = this["461t"]?.trimEnd('.', ' ') ?: title,
            num = this["461v"]?.let { Regex("\\d+").find(it)?.value?.toInt() },
            isbn = this["010a"]?.filter { it.isDigit() || it == 'X' || it == 'x' }.orEmpty(),
        )
    }
}
