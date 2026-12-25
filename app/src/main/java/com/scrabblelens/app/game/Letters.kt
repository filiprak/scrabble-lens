package com.scrabblelens.app.game

/** The Polish letter set, with the point values of the current Mattel edition (Ź = 9, F = 5). */
object Letters {
    /** Alphabet order; the letter model's classes use the same order. */
    const val ALPHABET = "AĄBCĆDEĘFGHIJKLŁMNŃOÓPRSŚTUWYZŹŻ"

    private val POINTS: Map<Char, Int> = buildMap {
        "AEINORSWZ".forEach { put(it, 1) }
        "CDKLMPTY".forEach { put(it, 2) }
        "BGHJŁU".forEach { put(it, 3) }
        "ĄĘFÓŚŻ".forEach { put(it, 5) }
        put('Ć', 6)
        put('Ń', 7)
        put('Ź', 9)
    }

    fun points(letter: Char): Int = POINTS[letter] ?: error("Not a Polish Scrabble letter: $letter")

    fun isLetter(char: Char): Boolean = char in POINTS
}
