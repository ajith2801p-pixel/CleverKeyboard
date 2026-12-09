package com.cleverkeyboard.app

import android.net.Uri
import com.cleverkeyboard.app.clipboard.ClipboardItem
import com.cleverkeyboard.app.clipboard.ScreenshotItem
import com.cleverkeyboard.app.clipboard.ScreenshotManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotAndClipboardTest {

    @Test
    fun testScreenshotRecencyThreshold() {
        val testUri: Uri? = null

        // Screenshot captured 0s ago (just taken)
        val shot0 = ScreenshotItem(testUri, "Screenshot_0.png", System.currentTimeMillis(), 0)
        assertTrue("0s old screenshot must be very recent (<=10s)", ScreenshotManager.isScreenshotVeryRecent(shot0, maxSeconds = 10))

        // Screenshot captured 5s ago
        val shot5 = ScreenshotItem(testUri, "Screenshot_5.png", System.currentTimeMillis() - 5000, 5)
        assertTrue("5s old screenshot must be very recent (<=10s)", ScreenshotManager.isScreenshotVeryRecent(shot5, maxSeconds = 10))

        // Screenshot captured 10s ago (threshold boundary)
        val shot10 = ScreenshotItem(testUri, "Screenshot_10.png", System.currentTimeMillis() - 10000, 10)
        assertTrue("10s old screenshot must be very recent (<=10s)", ScreenshotManager.isScreenshotVeryRecent(shot10, maxSeconds = 10))

        // Screenshot captured 11s ago (> 10s)
        val shot11 = ScreenshotItem(testUri, "Screenshot_11.png", System.currentTimeMillis() - 11000, 11)
        assertFalse("11s old screenshot must not be considered recent", ScreenshotManager.isScreenshotVeryRecent(shot11, maxSeconds = 10))

        // Screenshot captured 30s ago (> 10s)
        val shot30 = ScreenshotItem(testUri, "Screenshot_30.png", System.currentTimeMillis() - 30000, 30)
        assertFalse("30s old screenshot must not be considered recent", ScreenshotManager.isScreenshotVeryRecent(shot30, maxSeconds = 10))
    }

    @Test
    fun testClipboardItemImageProperties() {
        // Standard text clipboard item
        val textItem = ClipboardItem(
            text = "Hello world"
        )
        assertEquals("Hello world", textItem.text)
        assertFalse(textItem.isImage)
        assertNull(textItem.uriString)

        // Screenshot image clipboard item
        val imageItem = ClipboardItem(
            text = "Screenshot_2026.png",
            uriString = "content://media/external/images/media/42",
            isImage = true
        )
        assertEquals("Screenshot_2026.png", imageItem.text)
        assertTrue(imageItem.isImage)
        assertEquals("content://media/external/images/media/42", imageItem.uriString)
    }

    @Test
    fun testBuildCompatibleMimeTypesAndExtensions() {
        assertEquals(".png", ScreenshotManager.extensionForMimeType("image/png"))
        assertEquals(".jpg", ScreenshotManager.extensionForMimeType("image/jpeg"))
        assertEquals(".webp", ScreenshotManager.extensionForMimeType("image/webp"))

        val mimes = ScreenshotManager.buildCompatibleMimeTypes(
            actualMimeType = "image/jpeg",
            editorAcceptedMimes = arrayOf("image/png", "image/webp", "image/*")
        )
        // Actual MIME must be first for accurate content inspection, and editor-accepted subtypes preserved
        assertEquals("image/jpeg", mimes[0])
        assertTrue(mimes.contains("image/png"))
        assertTrue(mimes.contains("image/webp"))
    }

    @Test
    fun testSelectBestAcceptedMimeAndMagicSniffing() {
        // Editor restricting to image/jpeg forces JPEG target even for PNG screenshot
        assertEquals(
            "image/jpeg",
            ScreenshotManager.selectBestAcceptedMime("image/png", arrayOf("image/jpeg"))
        )
        // Wildcard preserves actual PNG mime
        assertEquals(
            "image/png",
            ScreenshotManager.selectBestAcceptedMime("image/png", arrayOf("image/*"))
        )
        assertEquals(
            "image/webp",
            ScreenshotManager.selectBestAcceptedMime("image/webp", arrayOf("*/*"))
        )

        // Header sniffing for PNG, JPEG, GIF, WEBP
        val pngHdr = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals("image/png", ScreenshotManager.sniffMimeFromHeader(pngHdr, pngHdr.size))

        val jpgHdr = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals("image/jpeg", ScreenshotManager.sniffMimeFromHeader(jpgHdr, jpgHdr.size))

        val webpHdr = "RIFF\u0000\u0000\u0000\u0000WEBP".encodeToByteArray()
        assertEquals("image/webp", ScreenshotManager.sniffMimeFromHeader(webpHdr, webpHdr.size))
    }

    @Test
    fun testClipboardEvictsOldestWhenFullSoNewCopiesAlwaysInsert() {
        val list = mutableListOf<ClipboardItem>()
        // Fill to capacity (50 items) with one pinned item that has the oldest timestamp
        list.add(ClipboardItem(id = "pinned-old", text = "Pinned note", timestamp = 1L, isPinned = true))
        for (i in 2..50) {
            list.add(ClipboardItem(id = "item-$i", text = "Clip $i", timestamp = i.toLong(), isPinned = false))
        }
        assertEquals(50, list.size)

        // Insert 51st newly copied item at front
        list.add(0, ClipboardItem(id = "newest-51", text = "New copy 51", timestamp = 100L, isPinned = false))
        com.cleverkeyboard.app.clipboard.ClipboardHistoryManager.evictIfOverLimit(list)

        assertEquals(50, list.size)
        assertTrue(list.any { it.id == "newest-51" })
        // Oldest unpinned ("item-2") was deleted while "pinned-old" stayed intact
        assertFalse(list.any { it.id == "item-2" })
        assertTrue(list.any { it.id == "pinned-old" })

        // Edge case: if all 50 items are pinned, oldest overall is evicted so new copy still inserts
        val allPinned = (1..50).map {
            ClipboardItem(id = "p-$it", text = "Pinned $it", timestamp = it.toLong(), isPinned = true)
        }.toMutableList()
        allPinned.add(0, ClipboardItem(id = "p-51", text = "Pinned 51", timestamp = 999L, isPinned = false))
        com.cleverkeyboard.app.clipboard.ClipboardHistoryManager.evictIfOverLimit(allPinned)
        assertEquals(50, allPinned.size)
        assertTrue(allPinned.any { it.id == "p-51" })
        assertFalse(allPinned.any { it.id == "p-1" })
    }

    @Test
    fun testGifSearchReturnsEmptyWhenNoMatch() {
        val noMatch = com.cleverkeyboard.app.gif.GifManager.searchGifs("zzzznonexistentqueryxyz")
        assertTrue("Unmatched GIF query must return empty list", noMatch.isEmpty())

        val matched = com.cleverkeyboard.app.gif.GifManager.searchGifs("laugh")
        assertTrue("Valid GIF query must return matching items", matched.isNotEmpty())
    }
}
