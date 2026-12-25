package com.scrabblelens.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import com.scrabblelens.app.vision.RgbImage

object PhotoLoader {
    /** Enough for sharp letters, small enough for memory. */
    private const val MAX_SIDE = 2600

    /** Decodes a photo upright (the decoder applies the EXIF rotation). */
    fun load(context: Context, uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val (w, h) = info.size.width to info.size.height
            val long = maxOf(w, h)
            if (long > MAX_SIDE) {
                decoder.setTargetSize(maxOf(1, w * MAX_SIDE / long), maxOf(1, h * MAX_SIDE / long))
            }
        }
}

fun Bitmap.toRgbImage(): RgbImage {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    return RgbImage(width, height, pixels)
}
