package com.cleverkeyboard.app.clipboard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Transparent helper activity to handle runtime media permissions and Gallery image picking
 * on behalf of the background InputMethodService (which cannot directly request permissions or launch ActivityResult contracts).
 */
class MediaHelperActivity : ComponentActivity() {

    companion object {
        const val ACTION_REQUEST_MEDIA_PERMISSION = "com.cleverkeyboard.app.action.REQUEST_MEDIA_PERMISSION"
        const val ACTION_PICK_GALLERY_IMAGE = "com.cleverkeyboard.app.action.PICK_GALLERY_IMAGE"

        const val ACTION_MEDIA_PERMISSION_RESULT = "com.cleverkeyboard.app.action.MEDIA_PERMISSION_RESULT"
        const val EXTRA_PERMISSION_GRANTED = "extra_permission_granted"

        const val ACTION_IMAGE_PICKED = "com.cleverkeyboard.app.action.IMAGE_PICKED"
        const val EXTRA_IMAGE_URI = "extra_image_uri"

        @Volatile
        var pendingReopenClipboard: Boolean = false

        fun requestMediaPermission(context: Context) {
            pendingReopenClipboard = true
            val intent = Intent(context, MediaHelperActivity::class.java).apply {
                action = ACTION_REQUEST_MEDIA_PERMISSION
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(intent)
        }

        fun launchGalleryPicker(context: Context) {
            pendingReopenClipboard = true
            val intent = Intent(context, MediaHelperActivity::class.java).apply {
                action = ACTION_PICK_GALLERY_IMAGE
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(intent)
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it }
        if (granted) {
            Toast.makeText(this, "Media access enabled! Screenshot detection active.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Photo permission denied. Tap 'Pick from Gallery' to select manually.", Toast.LENGTH_LONG).show()
        }
        val notifyIntent = Intent(ACTION_MEDIA_PERMISSION_RESULT).apply {
            putExtra(EXTRA_PERMISSION_GRANTED, granted)
            setPackage(packageName)
        }
        sendBroadcast(notifyIntent)
        finish()
    }

    private fun handlePickedUri(uri: Uri?) {
        if (uri != null) {
            try {
                // Save gallery-picked images into persistent cacheDir/images (never wiped by 120s screenshot cleaner)
                val mimeType = ScreenshotManager.resolveImageMimeType(this, uri)
                val ext = ScreenshotManager.extensionForMimeType(mimeType)
                val imagesDir = File(cacheDir, "images").apply { mkdirs() }
                val targetFile = File(imagesDir, "gallery_pick_${System.currentTimeMillis()}$ext")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (targetFile.exists() && targetFile.length() > 0L) {
                    val contentUri = FileProvider.getUriForFile(
                        this,
                        "$packageName.provider",
                        targetFile
                    )
                    ClipboardHistoryManager.addImageItem(this, contentUri, "Gallery Image")
                    Toast.makeText(this, "Image ready in Clipboard — tap to insert", Toast.LENGTH_SHORT).show()

                    val notifyIntent = Intent(ACTION_IMAGE_PICKED).apply {
                        putExtra(EXTRA_IMAGE_URI, contentUri.toString())
                        setPackage(packageName)
                    }
                    sendBroadcast(notifyIntent)
                } else {
                    Toast.makeText(this, "Unable to read selected image", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Unable to load selected image", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }

    private val pickVisualMediaLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        handlePickedUri(uri)
    }

    private val fallbackPickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        handlePickedUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        when (intent?.action) {
            ACTION_PICK_GALLERY_IMAGE -> {
                try {
                    pickVisualMediaLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (_: Exception) {
                    fallbackPickImageLauncher.launch("image/*")
                }
            }
            ACTION_REQUEST_MEDIA_PERMISSION -> {
                val permissions = when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES
                    )
                    else -> arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    )
                }
                permissionLauncher.launch(permissions)
            }
            else -> {
                finish()
            }
        }
    }
}
