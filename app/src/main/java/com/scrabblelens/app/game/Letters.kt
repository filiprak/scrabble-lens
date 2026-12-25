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

/** Letter values used for scoring: the defaults of [Letters], except for [changes]. */
class LetterValues private constructor(private val changes: Map<Char, Int>) {
    fun points(letter: Char): Int = changes[letter] ?: Letters.points(letter)

    /** A blank is always worth nothing. */
    fun points(tile: Tile): Int = if (tile.blank) 0 else points(tile.letter)

    fun isChanged(letter: Char): Boolean = letter in changes
    val isDefault: Boolean get() = changes.isEmpty()

    fun with(letter: Char, points: Int): LetterValues {
        require(points in RANGE)
        return LetterValues(if (points == Letters.points(letter)) changes - letter else changes + (letter to points))
    }

    /** Only the changed letters, such as "F4 Ź7". */
    fun encode(): String = changes.entries.joinToString(" ") { "${it.key}${it.value}" }

    override fun equals(other: Any?) = other is LetterValues && other.changes == changes
    override fun hashCode() = changes.hashCode()
    override fun toString() = "LetterValues(${encode()})"

    companion object {
        val RANGE = 0..99
        val DEFAULT = LetterValues(emptyMap())

        /** Reads [encode]'s format, skipping anything invalid. */
        fun decode(text: String): LetterValues = text.split(' ').fold(DEFAULT) { values, entry ->
            val letter = entry.firstOrNull()
            val points = entry.drop(1).toIntOrNull()
            if (letter != null && Letters.isLetter(letter) && points != null && points in RANGE) {
                values.with(letter, points)
            } else values
        }
    }
}
