package com.scrabblelens.app.live

/** Respells Polish words so that an English voice says them roughly right: "bajki" -> "baykee". */
object Pronunciation {
    private const val VOWELS = "aąeęioóuy"

    private val SOUNDS = mapOf(
        "dzi" to "j", "dź" to "j", "dż" to "j", "sz" to "sh", "cz" to "ch", "rz" to "zh", "ch" to "h",
        "ą" to "on", "ć" to "ch", "ę" to "en", "ł" to "w", "ń" to "n", "ó" to "oo", "ś" to "sh",
        "ź" to "zh", "ż" to "zh", "c" to "ts", "j" to "y", "u" to "oo", "w" to "v", "y" to "i",
    )

    fun forEnglish(word: String): String = buildString {
        val text = word.lowercase()
        var i = 0
        while (i < text.length) {
            val sound = (3 downTo 1).firstNotNullOfOrNull { length ->
                SOUNDS.entries.find { it.key.length == length && text.startsWith(it.key, i) }
            }
            if (sound != null) {
                append(sound.value)
                i += sound.key.length
                // The i of "dzi" is also the vowel unless another one follows
                if (sound.key == "dzi" && text.getOrNull(i)?.let { it in VOWELS } != true) append("ee")
            } else {
                val beforeVowel = text.getOrNull(i + 1)?.let { it in VOWELS } == true
                if (text[i] == 'i') append(if (beforeVowel) "y" else "ee") else append(text[i])
                i++
            }
        }
    }
}
