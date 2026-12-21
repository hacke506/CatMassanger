package com.example.massanger

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream

internal class GifImage : Exception()

internal fun ContentResolver.avatarBytes(uri: Uri): ByteArray {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    if (getType(uri).equals("image/gif", ignoreCase = true)) throw GifImage()
    fun stream() = requireNotNull(openInputStream(uri)).buffered()
    stream().use {
        if (it.read() == 71 && it.read() == 73 && it.read() == 70) throw GifImage()
    }
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(this, uri)) { decoder, info, _ ->
            if (info.mimeType == "image/gif") throw GifImage()
            val size = info.size
            val scale = 512.0 / maxOf(size.width, size.height)
            if (scale < 1) decoder.setTargetSize(
                (size.width * scale).toInt().coerceAtLeast(1),
                (size.height * scale).toInt().coerceAtLeast(1)
            )
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        stream().use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 512) {
            options.inSampleSize *= 2
        }
        stream().use { requireNotNull(BitmapFactory.decodeStream(it, null, options)) }
    }
    return ByteArrayOutputStream().use {
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        it.toByteArray()
    }
}
