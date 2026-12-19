package com.collection.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Recherche de séries (BD, romans…) dans Wikidata : gratuit, sans compte.
 * Une série = un élément dont les tomes pointent vers elle par « fait partie de la série » (P179).
 */
object Wikidata {
    // Wikidata demande un User-Agent identifiant l'appli.
    private const val UA = "CollectionApp (https://github.com/LupaRacing/collection-app-releases)"
    private const val API = "https://www.wikidata.org/w/api.php?format=json"

    /**
     * Types de volumes acceptés (livre, roman, album de BD, manga, œuvre littéraire…) : écarte
     * les épisodes, films, saisons et jeux vidéo qui forment aussi des « séries » dans Wikidata.
     * Liste fixe : la recherche par sous-classes fait expirer le serveur.
     */
    private const val WRITTEN = "VALUES ?t { wd:Q7725634 wd:Q47461344 wd:Q571 wd:Q8261 wd:Q2831984 wd:Q1004 " +
        "wd:Q725377 wd:Q8274 wd:Q747381 wd:Q1238720 wd:Q3331189 wd:Q1279564 wd:Q49084 wd:Q277759 " +
        "wd:Q14406742 wd:Q21198342 wd:Q1667921 wd:Q1760610 } ?v wdt:P31 ?t ."

    /** [volumes] déjà connus (BnF) ; null : à charger depuis Wikidata. */
    data class Found(
        val id: String,
        val title: String,
        val description: String,
        val count: Int,
        val volumes: List<Book>? = null,
    )

    /** Séries correspondant à [query], celles qui ont le plus de tomes d'abord. */
    suspend fun search(query: String): List<Found> = withContext(Dispatchers.IO) {
        val q = enc(query)
        // Recherche par début de nom (« tintin ») + plein texte (« astérix et obélix »).
        val prefix = json("$API&action=wbsearchentities&language=fr&uselang=fr&type=item&limit=10&search=$q")
            .getJSONArray("search").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("id") } }
        val fullText = json("$API&action=query&list=search&srlimit=10&srsearch=${enc("$query haswbstatement:P31")}")
            .getJSONObject("query").getJSONArray("search").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("title") } }
        val ids = (prefix + fullText).distinct().filter { it.matches(Regex("Q\\d+")) }
        if (ids.isEmpty()) return@withContext emptyList()
        sparql(
            """
            SELECT ?s ?sLabel ?sDescription (COUNT(DISTINCT ?v) AS ?n) WHERE {
              VALUES ?s { ${ids.joinToString(" ") { "wd:$it" }} }
              ?v wdt:P179 ?s .
              $WRITTEN
              SERVICE wikibase:label { bd:serviceParam wikibase:language "fr,mul,en". }
            } GROUP BY ?s ?sLabel ?sDescription ORDER BY DESC(?n)
            """,
        ).map { Found(it.qid("s"), it.text("sLabel"), it.text("sDescription"), it.text("n").toInt()) }
    }

    /** Les tomes d'une série, dans l'ordre (numérotés d'abord, puis hors-série par date). */
    suspend fun volumes(seriesId: String): List<Book> = withContext(Dispatchers.IO) {
        require(seriesId.matches(Regex("Q\\d+")))
        sparql(
            """
            SELECT ?v ?vLabel (SAMPLE(?n) AS ?num) (MIN(YEAR(?d)) AS ?year) (SAMPLE(?al) AS ?author) WHERE {
              ?v p:P179 ?st . ?st ps:P179 wd:$seriesId .
              $WRITTEN
              OPTIONAL { ?st pq:P1545 ?n . }
              OPTIONAL { ?v wdt:P577 ?d . }
              OPTIONAL { ?v wdt:P50 ?a . ?a rdfs:label ?al . FILTER(LANG(?al) IN ("fr", "mul", "en")) }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "fr,mul,en". }
            } GROUP BY ?v ?vLabel
            """,
        ).map {
            Book(
                id = it.qid("v"),
                num = it.text("num").toIntOrNull(),
                title = it.text("vLabel"),
                year = it.text("year").toIntOrNull(),
                type = "",
                hero = "",
                author = it.text("author"),
            )
        }.sortedWith(volumeOrder)
    }

    private fun sparql(query: String): List<JSONObject> {
        val a = json("https://query.wikidata.org/sparql?format=json&query=${enc(query.trimIndent())}")
            .getJSONObject("results").getJSONArray("bindings")
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    private fun JSONObject.text(key: String) = optJSONObject(key)?.optString("value") ?: ""
    private fun JSONObject.qid(key: String) = text(key).substringAfterLast('/')

    internal fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    internal fun json(url: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }
        if (conn.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${conn.responseCode}")
        return JSONObject(conn.inputStream.use { it.readBytes().decodeToString() })
    }
}
