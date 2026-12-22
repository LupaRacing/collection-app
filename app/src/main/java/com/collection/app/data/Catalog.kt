package com.collection.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Calendar

/**
 * Une collection suivie. [key] est aussi le nom du document Firestore qui stocke son état.
 * Quatre sont fixes ; les séries ajoutées par recherche ont la clé "serie_<id Wikidata>".
 */
data class Section(val key: String, val label: String) {
    val isBooks get() = this != COURANTES && this != COMMEMO

    companion object {
        val COURANTES = Section("courantes", "Pièces courantes")
        val COMMEMO = Section("commemoratives", "Commémoratives")
        val BECASSINE = Section("becassine", "Bécassine")
        val AGATHA = Section("agatha", "Agatha Christie")

        /** Les sections fixes, embarquées dans l'appli. */
        val entries = listOf(COURANTES, COMMEMO, BECASSINE, AGATHA)
    }
}

/** Ordre des volumes d'une série : numérotés d'abord, puis hors-série par date. */
val volumeOrder = compareBy<Book>({ it.num == null }, { it.num }, { it.year ?: Int.MAX_VALUE }, { it.title })

/** Série de livres ajoutée par le groupe depuis la recherche (stockée dans Firestore). */
data class Series(val id: String, val title: String, val books: List<Book>) {
    val section get() = Section("serie_$id", title)
}

data class Country(val id: String, val name: String, val firstYear: Int)

data class Commemo(
    val id: String,
    val year: Int,
    val country: String,
    val theme: String,
    val mintage: Long?,
)

data class Book(
    val id: String,
    val num: Int?,
    val title: String,
    val year: Int?,
    val type: String,
    val hero: String,
    val author: String = "",
    /** ISBN de l'édition (séries venant de la BnF) : trouve la couverture plus sûrement que le titre. */
    val isbn: String = "",
    /** Volumes ajoutés : adresse de la couverture trouvée ; "" = introuvable, null = pas encore cherchée. */
    val cover: String? = null,
)

/**
 * Catalogue fixe (ce qui existe), embarqué dans l'appli depuis le fichier Excel.
 * Ce que chacun possède est stocké à part, dans Firestore.
 */
class Catalog(
    val years: List<Int>,
    val countries: List<Country>,
    val commemos: List<Commemo>,
    val becassine: List<Book>,
    val agatha: List<Book>,
) {
    private val countryById = countries.associateBy { it.id }
    private val commemoById = commemos.associateBy { it.id }
    private val bookById = (becassine + agatha).associateBy { it.id }

    /** Séries ajoutées par le groupe, tenues à jour depuis Firestore par le ViewModel. */
    var series by mutableStateOf<List<Series>>(emptyList())

    /** Volumes ajoutés à la main aux collections fixes (Bécassine, Agatha), par clé de section. */
    var extras by mutableStateOf<Map<String, List<Book>>>(emptyMap())

    /** Toutes les sections : les fixes puis les séries ajoutées. */
    val sections get() = Section.entries + series.map { it.section }

    fun courantesYears(c: Country): List<Int> = years.filter { it >= c.firstYear }

    fun courantesId(c: Country, year: Int) = "${c.id}_$year"

    fun ids(section: Section): List<String> = when (section) {
        Section.COURANTES -> countries.flatMap { c -> courantesYears(c).map { courantesId(c, it) } }
        Section.COMMEMO -> commemos.map { it.id }
        else -> books(section).map { it.id }
    }

    fun books(section: Section): List<Book> = when (section) {
        Section.BECASSINE -> becassine + extras[section.key].orEmpty()
        Section.AGATHA -> agatha + extras[section.key].orEmpty()
        else -> series.firstOrNull { it.section == section }?.books ?: emptyList()
    }

    fun commemo(id: String) = commemoById[id]
    fun book(id: String) = bookById[id]
        ?: extras.values.firstNotNullOfOrNull { list -> list.firstOrNull { it.id == id } }
        ?: series.firstNotNullOfOrNull { s -> s.books.firstOrNull { it.id == id } }

    /** Libellé court d'un élément, utilisé dans l'activité et les messages. */
    fun label(section: Section, id: String): String = when (section) {
        Section.COURANTES -> {
            val countryId = id.substringBeforeLast('_')
            val year = id.substringAfterLast('_')
            "2 € ${countryById[countryId]?.name ?: countryId} $year"
        }
        Section.COMMEMO -> commemoById[id]?.let { "2 € commémo ${it.country} ${it.year}" } ?: id
        else -> book(id)?.title ?: id
    }

    companion object {
        fun load(context: Context): Catalog {
            val json = JSONObject(readAsset(context, "catalog.json"))

            val cour = json.getJSONObject("courantes")
            val yearsJson = cour.getJSONArray("years")
            val baseYears = (0 until yearsJson.length()).map { yearsJson.getInt(it) }
            // Les nouvelles années s'ajoutent toutes seules, sans mise à jour de l'appli.
            val lastYear = maxOf(baseYears.max(), Calendar.getInstance().get(Calendar.YEAR))
            val years = (baseYears.min()..lastYear).toList()

            val countriesJson = cour.getJSONArray("countries")
            val countries = (0 until countriesJson.length()).map {
                val o = countriesJson.getJSONObject(it)
                Country(o.getString("id"), o.getString("name"), o.getInt("firstYear"))
            }

            val commJson = json.getJSONArray("commemoratives")
            val commemos = (0 until commJson.length()).map {
                val o = commJson.getJSONObject(it)
                Commemo(
                    id = o.getString("id"),
                    year = o.getInt("year"),
                    country = o.getString("country"),
                    theme = o.optString("theme"),
                    mintage = if (o.isNull("mintage")) null else o.getLong("mintage"),
                )
            }

            fun books(key: String) = json.getJSONArray(key).let { arr ->
                (0 until arr.length()).map {
                    val o = arr.getJSONObject(it)
                    Book(
                        id = o.getString("id"),
                        num = if (o.isNull("num")) null else o.getInt("num"),
                        title = o.getString("title"),
                        year = if (o.isNull("year")) null else o.getInt("year"),
                        type = o.optString("type"),
                        hero = o.optString("hero"),
                    )
                }
            }

            return Catalog(years, countries, commemos, books("becassine"), books("agatha"))
        }

        /** État de départ (ce qui était déjà coché dans l'Excel), utilisé à la création d'une collection. */
        fun seed(context: Context): Map<String, Map<String, Map<String, Any>>> {
            val json = JSONObject(readAsset(context, "seed.json"))
            return Section.entries.associate { section ->
                val items = json.optJSONObject(section.key) ?: JSONObject()
                section.key to items.keys().asSequence().associateWith { id ->
                    val o = items.getJSONObject(id)
                    o.keys().asSequence().associateWith { o.get(it) }
                }
            }
        }

        private fun readAsset(context: Context, name: String) =
            context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
