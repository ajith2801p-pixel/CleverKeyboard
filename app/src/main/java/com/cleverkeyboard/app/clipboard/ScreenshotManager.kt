package com.cleverkeyboard.app.clipboard

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream

data class PreparedImageContent(
    val uri: Uri,
    val mimeType: String,
    val file: File? = null
)

data class ScreenshotItem(
    val uri: Uri?,
    val displayName: String,
    val dateAddedMs: Long,
    val ageSeconds: Long,
    val shareableUri: Uri? = null
) {
    fun getFormattedTime(): String {
        return when {
            ageSeconds <= 5 -> "Just now"
            ageSeconds < 60 -> "${ageSeconds}s ago"
            else -> "${ageSeconds / 60}m ${ageSeconds % 60}s ago"
        }
    }

    fun getRemainingSeconds(maxSeconds: Long = ScreenshotManager.EXPIRY_SECONDS): Long {
        return (maxSeconds - ageSeconds).coerceAtLeast(0L)
    }
}

object ScreenshotManager {
    private const val TAG = "ScreenshotManager"
    const val EXPIRY_SECONDS = 120L // Strictly 2 minutes (120 seconds) TTL

    /**
     * Checks if the app has permission to query media images.
     * Handles Android 14+ (API 34) READ_MEDIA_VISUAL_USER_SELECTED,
     * Android 13 (API 33) READ_MEDIA_IMAGES, and legacy READ_EXTERNAL_STORAGE.
     */
    fun hasMediaPermission(context: Context): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val full = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                val partial = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
                full || partial
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
            }
            else -> {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    /**
     * Queries MediaStore with directory/path filtering and recent timestamp filtering.
     * Guaranteed fast response without scanning through thousands of unrelated photos.
     */
    fun getRecentScreenshots(context: Context, maxSeconds: Long = EXPIRY_SECONDS): List<ScreenshotItem> {
        cleanExpiredCachedFiles(context)

        if (!hasMediaPermission(context)) {
            Log.d(TAG, "Media permission not granted to query MediaStore")
            val fallback = getFallbackClipboardImage(context)
            return if (fallback != null) listOf(fallback) else emptyList()
        }

        val results = mutableListOf<ScreenshotItem>()
        val nowMs = System.currentTimeMillis()
        val minTimestampSec = (nowMs / 1000L) - (maxSeconds + 30L) // Add 30s buffer for query

        try {
            val projection = mutableListOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATE_MODIFIED
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Images.Media.RELATIVE_PATH)
                    add(MediaStore.Images.Media.DATE_TAKEN)
                    add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                    add(MediaStore.MediaColumns.IS_PENDING)
                } else {
                    add(MediaStore.Images.Media.DATA)
                }
            }.toTypedArray()

            // Filter for screenshots in standard Android screenshot folders and naming patterns
            val selection = StringBuilder()
            val selectionArgs = mutableListOf<String>()

            selection.append("(${MediaStore.Images.Media.DATE_ADDED} >= ? OR ${MediaStore.Images.Media.DATE_MODIFIED} >= ?)")
            selectionArgs.add(minTimestampSec.toString())
            selectionArgs.add(minTimestampSec.toString())

            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

            val cursor = context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection.toString(),
                selectionArgs.toTypedArray(),
                sortOrder
            )

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val dateTakenCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                } else -1
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else {
                    c.getColumnIndex(MediaStore.Images.Media.DATA)
                }
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                } else -1

                while (c.moveToNext()) {
                    val isPending = if (pendingCol != -1) c.getInt(pendingCol) else 0
                    if (isPending == 1) continue

                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: ""
                    val dateAddedSec = c.getLong(dateCol)
                    val dateTakenMs = if (dateTakenCol != -1) c.getLong(dateTakenCol) else 0L
                    val path = if (pathCol != -1) c.getString(pathCol) ?: "" else ""
                    val bucket = if (bucketCol != -1) c.getString(bucketCol) ?: "" else ""

                    // Robust screenshot identification across Samsung, Xiaomi, Pixel, OnePlus, etc.
                    val isScreenshot = bucket.equals("Screenshots", ignoreCase = true) ||
                            bucket.equals("Screen shots", ignoreCase = true) ||
                            bucket.contains("Screenshot", ignoreCase = true) ||
                            bucket.contains("Captures", ignoreCase = true) ||
                            path.contains("screenshot", ignoreCase = true) ||
                            path.contains("screen_shot", ignoreCase = true) ||
                            name.contains("screenshot", ignoreCase = true) ||
                            name.startsWith("Screenshot", ignoreCase = true) ||
                            name.contains("screen_shot", ignoreCase = true)

                    if (isScreenshot) {
                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id
                        )

                        val timestampMs = when {
                            dateTakenMs > 0L -> dateTakenMs
                            dateAddedSec > 1_000_000_000_000L -> dateAddedSec
                            dateAddedSec > 0L -> dateAddedSec * 1000L
                            else -> nowMs
                        }

                        val ageSec = Math.max(0L, (nowMs - timestampMs) / 1000L)

                        if (ageSec <= maxSeconds) {
                            val shareable = if (results.size < 5) {
                                getShareableFileProviderUri(context, contentUri, id)
                            } else {
                                contentUri
                            }
                            results.add(
                                ScreenshotItem(
                                    uri = contentUri,
                                    displayName = name.ifBlank { "Screenshot" },
                                    dateAddedMs = timestampMs,
                                    ageSeconds = ageSec,
                                    shareableUri = shareable
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying MediaStore screenshots: ${e.message}")
        }

        // If MediaStore didn't yield anything, check system clipboard as secondary fallback
        if (results.isEmpty()) {
            val fallback = getFallbackClipboardImage(context)
            if (fallback != null) {
                results.add(fallback)
            }
        }

        return results
    }

    /**
     * Convenience method to fetch the single most recent screenshot.
     */
    fun getLatestScreenshot(context: Context): ScreenshotItem? {
        val list = getRecentScreenshots(context, EXPIRY_SECONDS)
        return list.firstOrNull()
    }

    /**
     * Resolves the image MIME type from ContentResolver, magic header bytes, or URI path extension.
     */
    fun resolveImageMimeType(context: Context, uri: Uri): String {
        try {
            val type = context.contentResolver.getType(uri)
            if (!type.isNullOrBlank() &&
                type.startsWith("image/", ignoreCase = true) &&
                !type.equals("image/*", ignoreCase = true)
            ) {
                return type.lowercase()
            }
        } catch (_: Exception) {}

        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(12)
                val read = stream.read(header)
                sniffMimeFromHeader(header, read)?.let { return it }
            }
        } catch (_: Exception) {}

        val lower = uri.toString().lowercase()
        return when {
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".gif") -> "image/gif"
            else -> "image/png"
        }
    }

    internal fun sniffMimeFromHeader(header: ByteArray, length: Int): String? {
        if (length >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }
        if (length >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        if (length >= 6 &&
            header[0] == 'G'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte()
        ) {
            return "image/gif"
        }
        if (length >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        return null
    }

    /**
     * Picks the single exact MIME type to send in ClipDescription based on editor capabilities.
     */
    fun selectBestAcceptedMime(actualMimeType: String, editorAcceptedMimes: Array<String>): String {
        val cleanActual = actualMimeType.ifBlank { "image/png" }.lowercase()
        if (editorAcceptedMimes.isEmpty()) return cleanActual

        val acceptsWildcard = editorAcceptedMimes.any {
            it.equals("image/*", ignoreCase = true) || it.equals("*/*", ignoreCase = true)
        }
        if (acceptsWildcard || editorAcceptedMimes.any { it.equals(cleanActual, ignoreCase = true) }) {
            return cleanActual
        }

        val preferredOrder = listOf("image/png", "image/jpeg", "image/jpg", "image/webp")
        for (pref in preferredOrder) {
            if (editorAcceptedMimes.any { it.equals(pref, ignoreCase = true) }) {
                return if (pref == "image/jpg") "image/jpeg" else pref
            }
        }
        return editorAcceptedMimes.firstOrNull {
            it.startsWith("image/", ignoreCase = true) && !it.equals("image/*", ignoreCase = true)
        }?.lowercase() ?: cleanActual
    }

    /**
     * Maps an image MIME type to a standard file extension.
     */
    fun extensionForMimeType(mimeType: String?): String {
        return when (mimeType?.lowercase()) {
            "image/jpeg", "image/jpg" -> ".jpg"
            "image/webp" -> ".webp"
            "image/gif" -> ".gif"
            else -> ".png"
        }
    }

    /**
     * Builds the ordered list of MIME types to attach in ClipDescription for InputContentInfoCompat,
     * prioritizing the true file MIME type while ensuring compatibility with apps that advertise specific subtypes.
     */
    fun buildCompatibleMimeTypes(actualMimeType: String, editorAcceptedMimes: Array<String>): Array<String> {
        val result = linkedSetOf<String>()
        result.add(actualMimeType.ifBlank { "image/png" })
        for (mime in editorAcceptedMimes) {
            if (mime.startsWith("image/", ignoreCase = true) && !mime.equals("image/*", ignoreCase = true)) {
                result.add(mime.lowercase())
            }
        }
        result.add("image/png")
        result.add("image/jpeg")
        return result.toTypedArray()
    }

    private fun resolveCacheFileFromProviderUri(context: Context, uri: Uri): File? {
        val providerAuthority = "${context.packageName}.provider"
        if (uri.authority != providerAuthority) return null
        val segments = uri.pathSegments
        if (segments.size < 2) return null
        val subFolder = when (segments[0]) {
            "cached_gifs" -> "gifs"
            "cached_images" -> "images"
            "cached_screenshots" -> "screenshots"
            else -> null
        }
        val fileName = segments.lastOrNull() ?: return null
        val candidate = if (subFolder != null) {
            File(File(context.cacheDir, subFolder), fileName)
        } else {
            File(context.cacheDir, segments.drop(1).joinToString(File.separator))
        }
        return if (candidate.exists() && candidate.length() > 0L) candidate else null
    }

    private fun cacheUriToFileInternal(
        context: Context,
        sourceUri: Uri,
        subFolder: String,
        stableKey: String?
    ): PreparedImageContent? {
        val providerAuthority = "${context.packageName}.provider"
        if (sourceUri.authority == providerAuthority) {
            val existingFile = resolveCacheFileFromProviderUri(context, sourceUri)
            if (existingFile != null) {
                return PreparedImageContent(sourceUri, resolveImageMimeType(context, sourceUri), existingFile)
            }
            // Fallback: verify stream readable via ContentResolver
            try {
                context.contentResolver.openAssetFileDescriptor(sourceUri, "r")?.use { afd ->
                    if (afd.length != 0L) {
                        return PreparedImageContent(sourceUri, resolveImageMimeType(context, sourceUri), null)
                    }
                }
            } catch (_: Exception) {}
            return null
        }

        try {
            val mimeType = resolveImageMimeType(context, sourceUri)
            val ext = extensionForMimeType(mimeType)
            val key = stableKey ?: (sourceUri.toString().hashCode().toLong() and 0xFFFFFFFFL).toString()
            val cacheFolder = File(context.cacheDir, subFolder).apply { mkdirs() }
            val cachedFile = File(cacheFolder, "shot_${key}$ext")
            if (cachedFile.exists() && cachedFile.length() == 0L) {
                cachedFile.delete()
            }
            if (!cachedFile.exists()) {
                val tempFile = File(cacheFolder, "shot_${key}_${System.nanoTime()}.tmp")
                var bytesCopied = 0L
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        bytesCopied = input.copyTo(output)
                        output.flush()
                    }
                }
                if (bytesCopied > 0L && tempFile.exists()) {
                    if (!tempFile.renameTo(cachedFile)) {
                        tempFile.copyTo(cachedFile, overwrite = true)
                        tempFile.delete()
                    }
                } else {
                    tempFile.delete()
                }
            }
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                val providerUri = FileProvider.getUriForFile(context, providerAuthority, cachedFile)
                return PreparedImageContent(providerUri, mimeType, cachedFile)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Could not cache URI for FileProvider: ${e.message}")
        }
        return null
    }

    /**
     * Converts any external content URI (MediaStore, SystemUI clipboard, Gallery) into a local
     * FileProvider URI owned by CleverKeyboard so target apps never hit SecurityException.
     */
    fun cacheUriToFileProvider(
        context: Context,
        sourceUri: Uri,
        subFolder: String = "screenshots",
        stableKey: String? = null
    ): Uri {
        return cacheUriToFileInternal(context, sourceUri, subFolder, stableKey)?.uri ?: sourceUri
    }

    /**
     * Materializes a verified, non-empty FileProvider URI + matched MIME type for commitContent() or clipboard.
     * Recovers from stale/evicted cache files using [fallbackUri] and transcodes if the editor restricts formats.
     */
    suspend fun prepareShareableImage(
        context: Context,
        primaryUri: Uri,
        fallbackUri: Uri? = null,
        acceptedEditorMimes: Array<String> = emptyArray()
    ): PreparedImageContent? {
        var prepared: PreparedImageContent? = null
        val urisToTry = listOfNotNull(primaryUri, fallbackUri).distinct()

        for (attempt in 0 until 3) {
            for (candidate in urisToTry) {
                prepared = cacheUriToFileInternal(context, candidate, "screenshots", null)
                if (prepared != null) break
            }
            if (prepared != null) break
            if (attempt < 2) delay(120L)
        }

        val resolved = prepared ?: return null
        val targetMime = selectBestAcceptedMime(resolved.mimeType, acceptedEditorMimes)
        if (targetMime == resolved.mimeType) {
            return resolved
        }
        return transcodeImageContent(context, resolved, targetMime) ?: resolved
    }

    /**
     * Transcodes a cached screenshot to JPEG (used when an editor prefers/only accepts JPEG or rejects huge PNGs).
     */
    fun transcodeToJpegFallback(context: Context, content: PreparedImageContent): PreparedImageContent? {
        if (content.mimeType == "image/jpeg") return content
        return transcodeImageContent(context, content, "image/jpeg")
    }

    private fun transcodeImageContent(
        context: Context,
        source: PreparedImageContent,
        targetMime: String
    ): PreparedImageContent? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (source.file != null) {
                BitmapFactory.decodeFile(source.file.absolutePath, bounds)
            } else {
                context.contentResolver.openInputStream(source.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            }
            var sampleSize = 1
            val maxDim = 1600
            while ((bounds.outWidth / sampleSize) > maxDim || (bounds.outHeight / sampleSize) > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize.coerceAtLeast(1) }
            val bitmap = source.file?.let { BitmapFactory.decodeFile(it.absolutePath, decodeOpts) }
                ?: context.contentResolver.openInputStream(source.uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return null
            try {
                val format = when (targetMime) {
                    "image/jpeg" -> Bitmap.CompressFormat.JPEG
                    "image/webp" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    else -> Bitmap.CompressFormat.PNG
                }
                val ext = extensionForMimeType(targetMime)
                val folder = File(context.cacheDir, "screenshots").apply { mkdirs() }
                val outKey = (source.uri.toString().hashCode().toLong() and 0xFFFFFFFFL).toString()
                val outFile = File(folder, "shot_conv_${outKey}$ext")
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(format, 92, out)
                    out.flush()
                }
                if (outFile.exists() && outFile.length() > 0L) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", outFile)
                    PreparedImageContent(uri, targetMime, outFile)
                } else null
            } finally {
                bitmap.recycle()
            }
        } catch (e: Exception) {
            Log.d(TAG, "Failed to transcode screenshot to $targetMime: ${e.message}")
            null
        }
    }

    /**
     * Converts a MediaStore or external content URI into a local cached FileProvider URI.
     * This avoids SecurityException in target apps (e.g. WhatsApp, Telegram) when commitContent() is invoked.
     */
    fun getShareableFileProviderUri(context: Context, mediaUri: Uri, id: Long): Uri {
        return cacheUriToFileProvider(context, mediaUri, "screenshots", id.toString())
    }

    /**
     * Cleans up expired temporary cached files in cacheDir/screenshots.
     * NEVER touches or deletes original images in the Android MediaStore / Gallery!
     */
    fun cleanExpiredCachedFiles(context: Context) {
        try {
            val cacheFolder = File(context.cacheDir, "screenshots")
            if (cacheFolder.exists() && cacheFolder.isDirectory) {
                val now = System.currentTimeMillis()
                val files = cacheFolder.listFiles() ?: return
                for (file in files) {
                    val ageMs = now - file.lastModified()
                    if (ageMs > (EXPIRY_SECONDS * 1000L)) {
                        file.delete()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun getFallbackClipboardImage(context: Context): ScreenshotItem? {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            val clip = cm?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val item = clip.getItemAt(0)
                val uri = item?.uri
                if (uri != null) {
                    val desc = clip.description
                    val hasImage = (0 until desc.mimeTypeCount).any { i ->
                        desc.getMimeType(i).startsWith("image/", ignoreCase = true)
                    }
                    if (hasImage) {
                        val label = desc.label?.toString() ?: "Recent screenshot"
                        val shareable = cacheUriToFileProvider(context, uri, "screenshots")
                        return ScreenshotItem(
                            uri = uri,
                            displayName = label,
                            dateAddedMs = System.currentTimeMillis(),
                            ageSeconds = 0L,
                            shareableUri = shareable
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Unable to query clipboard image: ${e.message}")
        }
        return null
    }

    fun isScreenshotVeryRecent(item: ScreenshotItem, maxSeconds: Long = EXPIRY_SECONDS): Boolean {
        return item.ageSeconds in 0..maxSeconds
    }
}
