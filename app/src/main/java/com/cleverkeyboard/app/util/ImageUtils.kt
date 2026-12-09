package com.cleverkeyboard.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileOutputStream

object ImageUtils {
    private const val TAG = "ImageUtils"

    /**
     * Efficiently decodes a downsampled bitmap from file to avoid OOM errors.
     */
    fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, options)

            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.ARGB_8888

            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding sampled bitmap: ${e.message}")
            null
        }
    }

    /**
     * Efficiently decodes a downsampled bitmap from a content Uri.
     * Uses 3-tier resilient decoding:
     * 1. ImageDecoder (Android 9+) for native hardware decoding & auto EXIF rotation.
     * 2. FileDescriptor direct decode for memory efficiency.
     * 3. Stream copy to temp cache file for maximum provider compatibility.
     */
    fun decodeSampledBitmapFromUri(context: Context, uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
        // Strategy 1: Modern ImageDecoder (API 28+) with automatic EXIF rotation & scaling
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    var inSample = 1
                    while ((w / inSample) >= reqWidth * 1.5 || (h / inSample) >= reqHeight * 1.5) {
                        inSample *= 2
                    }
                    if (inSample > 1) {
                        decoder.setTargetSampleSize(inSample)
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                if (bitmap != null) {
                    return bitmap.copy(Bitmap.Config.ARGB_8888, true)
                }
            } catch (e: Exception) {
                Log.w(TAG, "ImageDecoder failed, attempting fallback: ${e.message}")
            }
        }

        // Strategy 2: FileDescriptor decode (fast and avoids stream duplication)
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val fd = pfd.fileDescriptor
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFileDescriptor(fd, null, boundsOptions)

                val inSample = calculateInSampleSize(boundsOptions, reqWidth, reqHeight)
                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = inSample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = BitmapFactory.decodeFileDescriptor(fd, null, decodeOptions)
                if (bmp != null) {
                    return bmp.copy(Bitmap.Config.ARGB_8888, true)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "FileDescriptor decode failed, trying stream copy: ${e.message}")
        }

        // Strategy 3: Safely copy stream to a temporary cache file
        val cacheFile = File(context.cacheDir, "temp_picker_${System.currentTimeMillis()}.jpg")
        return try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                cacheFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (copied != null && copied > 0L && cacheFile.exists()) {
                decodeSampledBitmap(cacheFile, reqWidth, reqHeight)
            } else null
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding sampled bitmap from uri: ${e.message}")
            null
        } finally {
            try { cacheFile.delete() } catch (_: Exception) {}
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1

        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2

            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    /**
     * Fast software stack blur implementation for Android versions where RenderEffect is unavailable (< API 31).
     */
    fun fastSoftwareBlur(source: Bitmap, radius: Int): Bitmap {
        if (radius < 1) return source
        val width = source.width
        val height = source.height
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val wm = width - 1
        val hm = height - 1
        val wh = width * height
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        var rsum: Int
        var gsum: Int
        var bsum: Int
        var x: Int
        var y: Int
        var i: Int
        var p: Int
        var yp: Int
        var yi: Int
        var yw: Int
        val vmin = IntArray(Math.max(width, height))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (idx in 0 until 256 * divsum) {
            dv[idx] = (idx / divsum)
        }

        yi = 0
        yw = 0

        val stack = Array(div) { IntArray(3) }
        var stackpointer: Int
        var stackstart: Int
        var sir: IntArray
        var rbs: Int
        val r1 = radius + 1
        var routsum: Int
        var goutsum: Int
        var boutsum: Int
        var rinsum: Int
        var ginsum: Int
        var binsum: Int

        for (curY in 0 until height) {
            rinsum = 0
            ginsum = 0
            binsum = 0
            routsum = 0
            goutsum = 0
            boutsum = 0
            rsum = 0
            gsum = 0
            bsum = 0
            for (curI in -radius..radius) {
                p = pixels[yi + Math.min(wm, Math.max(curI, 0))]
                sir = stack[curI + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = (p and 0x0000ff)
                rbs = r1 - Math.abs(curI)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (curI > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
            }
            stackpointer = radius

            for (curX in 0 until width) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (curY == 0) {
                    vmin[curX] = Math.min(curX + radius + 1, wm)
                }
                p = pixels[yw + vmin[curX]]

                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = (p and 0x0000ff)

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer % div]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi++
            }
            yw += width
        }

        for (curX in 0 until width) {
            rinsum = 0
            ginsum = 0
            binsum = 0
            routsum = 0
            goutsum = 0
            boutsum = 0
            rsum = 0
            gsum = 0
            bsum = 0
            yp = -radius * width
            for (curI in -radius..radius) {
                yi = Math.max(0, yp) + curX
                sir = stack[curI + radius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                rbs = r1 - Math.abs(curI)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (curI > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (curI < hm) {
                    yp += width
                }
            }
            yi = curX
            stackpointer = radius
            for (curY in 0 until height) {
                pixels[yi] = (0xff000000.toInt() and pixels[yi]) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (curX == 0) {
                    vmin[curY] = Math.min(curY + r1, hm) * width
                }
                p = curX + vmin[curY]

                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi += width
            }
        }

        out.setPixels(pixels, 0, width, 0, 0, width, height)
        return out
    }

    /**
     * Crops, applies brightness, and saves image to app-private storage.
     */
    fun processAndSaveWallpaper(
        sourceBitmap: Bitmap,
        cropRectNorm: RectF,
        brightnessFactor: Float, // 0.5f to 1.5f (1.0f = normal)
        targetFile: File,
        targetWidth: Int = 1080,
        targetHeight: Int = 720
    ): Boolean {
        return try {
            val srcWidth = sourceBitmap.width
            val srcHeight = sourceBitmap.height

            val left = (cropRectNorm.left * srcWidth).toInt().coerceIn(0, srcWidth - 1)
            val top = (cropRectNorm.top * srcHeight).toInt().coerceIn(0, srcHeight - 1)
            val right = (cropRectNorm.right * srcWidth).toInt().coerceIn(left + 1, srcWidth)
            val bottom = (cropRectNorm.bottom * srcHeight).toInt().coerceIn(top + 1, srcHeight)

            val cropped = Bitmap.createBitmap(sourceBitmap, left, top, right - left, bottom - top)
            val scaled = Bitmap.createScaledBitmap(cropped, targetWidth, targetHeight, true)
            if (cropped != sourceBitmap && cropped != scaled) {
                cropped.recycle()
            }

            // Apply brightness adjustment via ColorMatrix
            val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            if (brightnessFactor != 1.0f) {
                val cm = ColorMatrix(
                    floatArrayOf(
                        brightnessFactor, 0f, 0f, 0f, 0f,
                        0f, brightnessFactor, 0f, 0f, 0f,
                        0f, 0f, brightnessFactor, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                paint.colorFilter = ColorMatrixColorFilter(cm)
            }

            canvas.drawBitmap(scaled, 0f, 0f, paint)
            if (scaled != output) {
                scaled.recycle()
            }

            // Save as high-quality WebP or JPEG
            FileOutputStream(targetFile).use { out ->
                output.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            output.recycle()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error processing and saving wallpaper: ${e.message}")
            false
        }
    }
}
