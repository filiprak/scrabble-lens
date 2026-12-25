package com.scrabblelens.app.game

import java.io.InputStream
import java.nio.ByteBuffer

/**
 * The words that may be played, as a graph with shared endings, made by
 * tools/build_dictionary.py (which describes the format). A node is the index of its first edge.
 */
class Lexicon(input: InputStream) {
    val root: Int
    private val edges: IntArray

    init {
        val data = ByteBuffer.wrap(input.use { it.readBytes() }).asIntBuffer()
        root = data.get()
        edges = IntArray(data.get())
        data.get(edges)
    }

    fun edge(index: Int): Int = edges[index]

    /** The edge of [node] with [letter] (an index in [Letters.ALPHABET]); -1 if there is none. */
    fun find(node: Int, letter: Int): Int {
        var i = node
        if (i == 0) return -1
        while (true) {
            val edge = edges[i++]
            if (letterOf(edge) == letter) return edge
            if (isLast(edge)) return -1
        }
    }

    operator fun contains(word: String): Boolean {
        var node = root
        var ends = false
        for (char in word) {
            val edge = find(node, Letters.ALPHABET.indexOf(char))
            if (edge < 0) return false
            ends = endsWord(edge)
            node = next(edge)
        }
        return ends
    }

    companion object {
        fun letterOf(edge: Int): Int = edge and 31
        fun endsWord(edge: Int): Boolean = edge and 32 != 0
        fun isLast(edge: Int): Boolean = edge and 64 != 0
        fun next(edge: Int): Int = edge ushr 7
    }
}
