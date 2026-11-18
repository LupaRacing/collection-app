package com.collection.app.data

import android.content.Context
import org.json.JSONObject
import java.util.Calendar

/** Les quatre collections suivies. [key] est aussi le nom du document Firestore qui stocke leur état. */
enum class Section(val key: String, val label: String) {
    COURANTES("courantes", "Pièces courantes"),
    COMMEMO("commemoratives", "Commémoratives"),
    BECASSINE("becassine", "Bécassine"),
    AGATHA("agatha", "Agatha Christie"),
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

    fun courantesYears(c: Country): List<Int> = years.filter { it >= c.firstYear }

    fun courantesId(c: Country, year: Int) = "${c.id}_$year"

    fun ids(section: Section): List<String> = when (section) {
        Section.COURANTES -> countries.flatMap { c -> courantesYears(c).map { courantesId(c, it) } }
        Section.COMMEMO -> commemos.map { it.id }
        Section.BECASSINE -> becassine.map { it.id }
        Section.AGATHA -> agatha.map { it.id }
    }

    fun books(section: Section): List<Book> = if (section == Section.BECASSINE) becassine else agatha

    fun commemo(id: String) = commemoById[id]
    fun book(id: String) = bookById[id]

    /** Libellé court d'un élément, utilisé dans l'activité et les messages. */
    fun label(section: Section, id: String): String = when (section) {
        Section.COURANTES -> {
            val countryId = id.substringBeforeLast('_')
            val year = id.substringAfterLast('_')
            "2 € ${countryById[countryId]?.name ?: countryId} $year"
        }
        Section.COMMEMO -> commemoById[id]?.let { "2 € commémo ${it.country} ${it.year}" } ?: id
        Section.BECASSINE, Section.AGATHA -> bookById[id]?.title ?: id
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
