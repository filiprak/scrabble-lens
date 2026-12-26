package com.scrabblelens.app.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScanQueueTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun ScanQueue.add(text: String) = add(text.byteInputStream())
    private val ScanQueue.first get() = head()?.readText()

    @Test
    fun photosKeepTheirOrderAndSurviveARestart() {
        ScanQueue(folder.root).run { for (i in 1..12) add("$i") }
        val queue = ScanQueue(folder.root)
        assertEquals(12, queue.size)
        for (i in 1..12) {
            assertEquals("$i", queue.first)
            queue.dropHead()
        }
        assertNull(queue.head())
    }

    @Test
    fun countedPhotoComesBackInFront() {
        val queue = ScanQueue(folder.root)
        queue.add("a")
        queue.headCounted()
        queue.add("b")
        queue.add("c")
        assertEquals(2, queue.size)
        assertTrue(queue.takeBack())
        assertEquals("a", queue.first)
        assertEquals(3, queue.size)
        assertFalse(queue.takeBack())
    }

    @Test
    fun headCanBeReplaced() {
        val queue = ScanQueue(folder.root)
        queue.add("a")
        queue.add("b")
        queue.replaceHead("new".byteInputStream())
        assertEquals("new", queue.first)
        assertEquals(2, queue.size)
        queue.clear()
        assertEquals(0, queue.size)
    }
}
