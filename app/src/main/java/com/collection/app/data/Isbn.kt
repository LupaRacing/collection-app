package com.collection.app.data

/** Code-barres d'un livre (EAN-13 = ISBN-13) et rapprochement avec les volumes des collections. */
object Isbn {
    /** ISBN-13 sans tirets (un ISBN-10 est converti) ; null si ce n'est pas un ISBN. */
    fun to13(raw: String): String? {
        val s = raw.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase()
        return when {
            s.length == 13 && (s.startsWith("978") || s.startsWith("979")) && s.all { it.isDigit() } -> s
            s.length == 10 && s.take(9).all { it.isDigit() } -> "978" + s.take(9) + check13("978" + s.take(9))
            else -> null
        }
    }

    /** ISBN-10 des livres d'avant 2007 (seul connu de certaines notices) ; null pour les 979. */
    fun to10(isbn13: String): String? {
        if (!isbn13.startsWith("978") || isbn13.length != 13) return null
        val d9 = isbn13.substring(3, 12)
        val r = (11 - d9.mapIndexed { i, c -> (c - '0') * (10 - i) }.sum() % 11) % 11
        return d9 + if (r == 10) 'X' else '0' + r
    }

    private fun check13(d12: String): Char =
        '0' + (10 - d12.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10) % 10

    /** Volume dont le titre est celui trouvé pour l'ISBN (le même numéro départage les doublons). */
    fun match(title: String, num: Int?, books: List<Pair<Section, Book>>): Pair<Section, Book>? {
        val w = Covers.words(title)
        if (w.isEmpty()) return null
        val same = books.filter { Covers.words(it.second.title) == w }
        // Titre un peu différent selon les éditions (« Astérix chez les Belges » / « … Belges (édition 2019) »).
        val close = same.ifEmpty {
            books.filter { val b = Covers.words(it.second.title); minOf(b.size, w.size) >= 2 && (w.containsAll(b) || b.containsAll(w)) }
        }
        return close.firstOrNull { num != null && it.second.num == num } ?: close.firstOrNull()
    }

    // Vérification rapide, lancée par IsbnTest.
    internal fun selfCheck() {
        check(to13("2-01-210133-0") == "9782012101333")
        check(to10("9782012101333") == "201210133X")
        check(to10("9780306406157") == "0306406152")
        check(to13("123") == null)
        val s = Section("x", "X")
        val books = listOf(s to Book("a", 1, "Astérix le Gaulois", null, "", ""), s to Book("b", 2, "La Serpe d'or", null, "", ""))
        check(match("ASTERIX LE GAULOIS", null, books)?.second?.id == "a")
        check(match("La serpe d'or : édition spéciale", null, books)?.second?.id == "b")
        check(match("Tintin au Tibet", null, books) == null)
    }
}
