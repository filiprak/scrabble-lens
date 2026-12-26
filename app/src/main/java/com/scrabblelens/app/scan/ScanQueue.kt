package com.scrabblelens.app.scan

import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Photos waiting to be read, in the order they were taken. They are files in [dir], so they
 * survive the app being closed. The last photo that counted is kept until the next one counts, so
 * that its move can be taken back to be checked.
 */
class ScanQueue(private val dir: File) {
    private val countedDir = File(dir, "counted")

    init {
        countedDir.mkdirs()
        dir.listFiles { file -> file.isFile && file.extension != EXTENSION }?.forEach { it.delete() } // unfinished
    }

    private fun photos(from: File): List<File> =
        from.listFiles { file -> file.isFile && file.extension == EXTENSION }.orEmpty().sortedBy { it.name }

    val size: Int get() = photos(dir).size
    fun head(): File? = photos(dir).firstOrNull()

    @Synchronized
    fun add(photo: InputStream) {
        val last = (photos(dir) + photos(countedDir)).maxOfOrNull { it.nameWithoutExtension.toLongOrNull() ?: 0 } ?: 0
        write(photo, File(dir, "%012d.$EXTENSION".format(last + 1)))
    }

    /** Puts a new photo in the place of the first one. */
    @Synchronized
    fun replaceHead(photo: InputStream) {
        val head = head()
        if (head == null) add(photo) else write(photo, head)
    }

    /** The first photo counted: it leaves the queue but is kept for [takeBack]. */
    fun headCounted() {
        val head = head() ?: return
        photos(countedDir).forEach { it.delete() }
        head.renameTo(File(countedDir, head.name))
    }

    /** Puts the last counted photo back in front; false if there is none. */
    fun takeBack(): Boolean {
        val photo = photos(countedDir).lastOrNull() ?: return false
        return photo.renameTo(File(dir, photo.name))
    }

    fun dropHead() {
        head()?.delete()
    }

    fun clear() = (photos(dir) + photos(countedDir)).forEach { it.delete() }

    /** Writes aside first, so that a half-written photo is never read. */
    private fun write(photo: InputStream, target: File) {
        val part = File(dir, "${target.name}.part")
        part.outputStream().use { photo.copyTo(it) }
        if (!part.renameTo(target)) throw IOException("Can't store the photo")
    }

    private companion object {
        const val EXTENSION = "jpg"
    }
}
