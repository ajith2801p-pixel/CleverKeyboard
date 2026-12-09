package com.cleverkeyboard.app.ui.theme

import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleverkeyboard.app.data.KeyboardTheme
import com.cleverkeyboard.app.ui.components.KeyboardLivePreview
import com.cleverkeyboard.app.ui.viewmodel.SettingsViewModel
import com.cleverkeyboard.app.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private data class WallpaperStylePreset(
    val label: String,
    val darkOverlay: Float,
    val blur: Float,
    val keyTransparency: Float,
    val brightness: Float,
    val keyBgColor: Int,
    val keyTextColor: Int
)

private val WALLPAPER_STYLE_PRESETS = listOf(
    WallpaperStylePreset(
        label = "Frosted",
        darkOverlay = 0.25f,
        blur = 10f,
        keyTransparency = 0.55f,
        brightness = 1.0f,
        keyBgColor = android.graphics.Color.parseColor("#292D36"),
        keyTextColor = android.graphics.Color.WHITE
    ),
    WallpaperStylePreset(
        label = "Ultra Clear",
        darkOverlay = 0.15f,
        blur = 0f,
        keyTransparency = 0.72f,
        brightness = 1.05f,
        keyBgColor = android.graphics.Color.parseColor("#111318"),
        keyTextColor = android.graphics.Color.WHITE
    ),
    WallpaperStylePreset(
        label = "Air Light",
        darkOverlay = 0.08f,
        blur = 6f,
        keyTransparency = 0.32f,
        brightness = 1.10f,
        keyBgColor = android.graphics.Color.WHITE,
        keyTextColor = android.graphics.Color.parseColor("#111827")
    ),
    WallpaperStylePreset(
        label = "Crisp Dark",
        darkOverlay = 0.52f,
        blur = 4f,
        keyTransparency = 0.30f,
        brightness = 0.95f,
        keyBgColor = android.graphics.Color.parseColor("#17191F"),
        keyTextColor = android.graphics.Color.WHITE
    )
)

private fun clampPanOffset(
    candidate: Offset,
    bitmap: Bitmap?,
    viewport: IntSize,
    scale: Float
): Offset {
    if (bitmap == null || viewport.width <= 0 || viewport.height <= 0) return Offset.Zero
    val imgW = bitmap.width.toFloat().coerceAtLeast(1f)
    val imgH = bitmap.height.toFloat().coerceAtLeast(1f)
    val viewW = viewport.width.toFloat()
    val viewH = viewport.height.toFloat()
    val baseScale = maxOf(viewW / imgW, viewH / imgH)
    val dispW = imgW * baseScale * scale
    val dispH = imgH * baseScale * scale
    val maxPanX = ((dispW - viewW) / 2f).coerceAtLeast(0f)
    val maxPanY = ((dispH - viewH) / 2f).coerceAtLeast(0f)
    return Offset(
        x = candidate.x.coerceIn(-maxPanX, maxPanX),
        y = candidate.y.coerceIn(-maxPanY, maxPanY)
    )
}

private fun calculateNormalizedCropRect(
    bitmap: Bitmap,
    viewport: IntSize,
    scale: Float,
    offset: Offset
): RectF {
    val imgW = bitmap.width.toFloat().coerceAtLeast(1f)
    val imgH = bitmap.height.toFloat().coerceAtLeast(1f)
    val viewW = viewport.width.toFloat().coerceAtLeast(1f)
    val viewH = viewport.height.toFloat().coerceAtLeast(1f)
    val baseScale = maxOf(viewW / imgW, viewH / imgH)
    val dispW = (imgW * baseScale * scale).coerceAtLeast(viewW)
    val dispH = (imgH * baseScale * scale).coerceAtLeast(viewH)

    val normWidth = (viewW / dispW).coerceIn(0.05f, 1.0f)
    val normHeight = (viewH / dispH).coerceIn(0.05f, 1.0f)
    val normLeft = ((0.5f - normWidth / 2f) - (offset.x / dispW)).coerceIn(0f, 1f - normWidth)
    val normTop = ((0.5f - normHeight / 2f) - (offset.y / dispH)).coerceIn(0f, 1f - normHeight)
    return RectF(normLeft, normTop, normLeft + normWidth, normTop + normHeight)
}

@Composable
fun WallpaperEditorScreen(
    sourceUri: Uri,
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit,
    onApplied: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val baseTheme = viewModel.uiState.collectAsState().value.currentTheme
    val existingCustom = baseTheme.id == "photo_custom" || baseTheme.id.startsWith("wallpaper_")
    var wallpaperName by remember { mutableStateOf("") }

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var isLoadingImage by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    // Transform State (Zoom, Pan, Crop)
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var cropViewportSize by remember { mutableStateOf(IntSize.Zero) }
    var previewViewportSize by remember { mutableStateOf(IntSize.Zero) }

    // Visual Controls (preserve prior custom settings when tweaking, else balanced Gboard defaults)
    var brightness by remember { mutableStateOf(1.0f) }
    var darkOverlay by remember { mutableStateOf(if (existingCustom) baseTheme.photoDarkness.coerceIn(0f, 0.85f) else 0.28f) }
    var blur by remember { mutableStateOf(if (existingCustom) baseTheme.photoBlur.coerceIn(0f, 25f) else 0f) }
    var keyTransparency by remember {
        mutableStateOf(
            if (existingCustom) (1.0f - baseTheme.keyOpacity).coerceIn(0f, 0.90f) else 0.50f
        )
    }

    // Key Colors
    var keyTextColor by remember {
        mutableStateOf(if (existingCustom) baseTheme.keyTextColor else android.graphics.Color.WHITE)
    }
    var keyBgColor by remember {
        mutableStateOf(
            if (existingCustom) baseTheme.keyBgColor else android.graphics.Color.parseColor("#292D36")
        )
    }
    var accentColor by remember {
        mutableStateOf(
            if (existingCustom) baseTheme.accentColor else android.graphics.Color.parseColor("#80BFFF")
        )
    }

    // Load bitmap efficiently on background thread
    LaunchedEffect(sourceUri) {
        isLoadingImage = true
        loadError = null
        scale = 1f
        offset = Offset.Zero
        withContext(Dispatchers.IO) {
            val bmp = ImageUtils.decodeSampledBitmapFromUri(context, sourceUri, 1280, 960)
            withContext(Dispatchers.Main) {
                isLoadingImage = false
                if (bmp != null) {
                    sourceBitmap = bmp
                } else {
                    loadError = "Unable to read image from gallery. Please select another photo."
                }
            }
        }
    }

    val previewTheme = remember(
        darkOverlay, blur, keyTransparency, keyTextColor, keyBgColor, accentColor,
        baseTheme.keyShape, baseTheme.keyboardHeightPercent, baseTheme.showNumberRow, baseTheme.keyBordersMode
    ) {
        baseTheme.copy(
            id = "preview_photo",
            name = "Wallpaper Preview",
            photoPath = null, // Background rendered beneath transparent live preview
            photoDarkness = darkOverlay,
            photoBlur = blur,
            keyOpacity = (1.0f - keyTransparency).coerceIn(0.08f, 1f),
            keyBgColor = keyBgColor,
            keyTextColor = keyTextColor,
            accentColor = accentColor,
            keyboardBgColor = android.graphics.Color.TRANSPARENT,
            toolbarTextColor = keyTextColor,
            functionKeyColor = null
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF17191F))
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Header Bar (fixed single-line layout so "Apply" never wraps)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = Color(0xFFF2F5FA)
                    )
                }

                Text(
                    text = "Wallpaper Studio",
                    color = Color(0xFFF2F5FA),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )

                TextButton(
                    onClick = {
                        scale = 1f
                        offset = Offset.Zero
                        brightness = 1.0f
                        darkOverlay = 0.28f
                        blur = 0f
                        keyTransparency = 0.50f
                        keyTextColor = android.graphics.Color.WHITE
                        keyBgColor = android.graphics.Color.parseColor("#292D36")
                        accentColor = android.graphics.Color.parseColor("#80BFFF")
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Reset",
                        color = Color(0xFF929AA8),
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Button(
                    enabled = !isProcessing && !isLoadingImage,
                    onClick = {
                        val bmp = sourceBitmap
                        if (bmp == null) {
                            Toast.makeText(
                                context,
                                loadError ?: "Could not load image. Please select another photo.",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        isProcessing = true
                        scope.launch(Dispatchers.IO) {
                            val timestamp = System.currentTimeMillis()
                            val targetFile = File(context.filesDir, "custom_keyboard_bg_$timestamp.jpg")

                            val cropRect = calculateNormalizedCropRect(
                                bitmap = bmp,
                                viewport = cropViewportSize,
                                scale = scale,
                                offset = offset
                            )

                            val success = ImageUtils.processAndSaveWallpaper(
                                sourceBitmap = bmp,
                                cropRectNorm = cropRect,
                                brightnessFactor = brightness,
                                targetFile = targetFile
                            )

                            withContext(Dispatchers.Main) {
                                isProcessing = false
                                if (success) {
                                    viewModel.applyCustomWallpaper(
                                        photoPath = targetFile.absolutePath,
                                        darkness = darkOverlay,
                                        blur = blur,
                                        keyOpacity = (1.0f - keyTransparency).coerceIn(0.08f, 1f),
                                        keyBgColor = keyBgColor,
                                        keyTextColor = keyTextColor,
                                        accentColor = accentColor,
                                        wallpaperName = wallpaperName.ifBlank { "My Wallpaper" }
                                    )
                                    Toast.makeText(context, "Wallpaper saved & applied!", Toast.LENGTH_SHORT).show()
                                    onApplied()
                                } else {
                                    Toast.makeText(context, "Failed to save wallpaper", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF80BFFF),
                        disabledContainerColor = Color(0xFF3E4C5E)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = Color(0xFF17191F),
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = "Apply",
                            color = Color(0xFF17191F),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Scrollable Editor Content
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Crop instructions + quick re-center
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Move & scale photo to frame keyboard",
                        color = Color(0xFF929AA8),
                        fontSize = 12.sp
                    )
                    if (scale != 1f || offset != Offset.Zero) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reset crop",
                                tint = Color(0xFF80BFFF),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Re-center",
                                color = Color(0xFF80BFFF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Crop Viewport matched to 3:2 keyboard output aspect ratio (1080x720)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.5f)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.5.dp, Color(0xFF3E4A5C), RoundedCornerShape(18.dp))
                        .background(Color.Black)
                        .clipToBounds()
                        .onSizeChanged { cropViewportSize = it }
                        .pointerInput(sourceBitmap, cropViewportSize) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                offset = clampPanOffset(
                                    candidate = offset + pan,
                                    bitmap = sourceBitmap,
                                    viewport = cropViewportSize,
                                    scale = newScale
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoadingImage) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = Color(0xFF80BFFF),
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 3.dp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Loading photo from gallery...",
                                color = Color(0xFF929AA8),
                                fontSize = 12.sp
                            )
                        }
                    } else if (loadError != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = loadError ?: "Failed to load image",
                                color = Color(0xFFF87171),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF343943)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Select Another Photo", fontSize = 12.sp, color = Color.White)
                            }
                        }
                    } else {
                        sourceBitmap?.let { bmp ->
                            val brightnessFilter = remember(brightness) {
                                ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(brightness, brightness, brightness, 1f) })
                            }
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Wallpaper Crop",
                                contentScale = ContentScale.Crop,
                                colorFilter = brightnessFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = scale,
                                        scaleY = scale,
                                        translationX = offset.x,
                                        translationY = offset.y
                                    )
                            )
                        }

                        // Subtle rule-of-thirds crop grid like Gboard
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val gridColor = Color.White.copy(alpha = 0.22f)
                            drawLine(
                                color = gridColor,
                                start = Offset(size.width / 3f, 0f),
                                end = Offset(size.width / 3f, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                color = gridColor,
                                start = Offset(size.width * 2f / 3f, 0f),
                                end = Offset(size.width * 2f / 3f, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, size.height / 3f),
                                end = Offset(size.width, size.height / 3f),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, size.height * 2f / 3f),
                                end = Offset(size.width, size.height * 2f / 3f),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                }

                // Quick Gboard-style Presets Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (preset in WALLPAPER_STYLE_PRESETS) {
                        Surface(
                            color = Color(0xFF232833),
                            shape = RoundedCornerShape(20.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF343943)),
                            modifier = Modifier.clickable {
                                darkOverlay = preset.darkOverlay
                                blur = preset.blur
                                keyTransparency = preset.keyTransparency
                                brightness = preset.brightness
                                keyBgColor = preset.keyBgColor
                                keyTextColor = preset.keyTextColor
                            }
                        ) {
                            Text(
                                text = preset.label,
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Live Keyboard Preview over Wallpaper
                Text(
                    text = "Live Keyboard Preview",
                    color = Color(0xFFF2F5FA),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                // Optional Wallpaper Name for saving into library
                OutlinedTextField(
                    value = wallpaperName,
                    onValueChange = { wallpaperName = it },
                    label = { Text("Wallpaper Name (Optional)", color = Color(0xFF929AA8), fontSize = 12.sp) },
                    placeholder = { Text("e.g. Cricket Stadium, Minimal Teal", color = Color(0xFF6B7280), fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFFF2F5FA),
                        unfocusedTextColor = Color(0xFFF2F5FA),
                        focusedBorderColor = Color(0xFF80BFFF),
                        unfocusedBorderColor = Color(0xFF343943),
                        cursorColor = Color(0xFF80BFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .clipToBounds()
                        .onSizeChanged { previewViewportSize = it }
                ) {
                    // Wallpaper background synchronized with exact crop/zoom/pan
                    sourceBitmap?.let { bmp ->
                        val brightnessFilter = remember(brightness) {
                            ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(brightness, brightness, brightness, 1f) })
                        }
                        val imgW = bmp.width.toFloat().coerceAtLeast(1f)
                        val imgH = bmp.height.toFloat().coerceAtLeast(1f)
                        val cropW = cropViewportSize.width.toFloat().coerceAtLeast(1f)
                        val cropH = cropViewportSize.height.toFloat().coerceAtLeast(1f)
                        val prevW = previewViewportSize.width.toFloat().coerceAtLeast(cropW)
                        val prevH = previewViewportSize.height.toFloat().coerceAtLeast(cropH)
                        val cropDispScale = maxOf(cropW / imgW, cropH / imgH)
                        val prevDispScale = maxOf(prevW / imgW, prevH / imgH)
                        val ratio = if (cropDispScale > 0f) prevDispScale / cropDispScale else 1f

                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = brightnessFilter,
                            modifier = Modifier
                                .matchParentSize()
                                .then(if (blur > 0.5f) Modifier.blur((blur / 2.2f).dp) else Modifier)
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x * ratio,
                                    translationY = offset.y * ratio
                                )
                        )
                    }

                    // Dark overlay simulation matching applyCustomWallpaper overlay
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = darkOverlay))
                    )

                    // Transparent keyboard surface so wallpaper & blur shine through translucent keycaps
                    KeyboardLivePreview(
                        theme = previewTheme,
                        transparentBackground = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Tuning Sliders
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF20242D)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF343943), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Wallpaper Adjustments",
                            color = Color(0xFFF2F5FA),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        EditorSliderRow(
                            label = "Dark Overlay (Contrast)",
                            valueText = "${(darkOverlay * 100).roundToInt()}%",
                            value = darkOverlay,
                            valueRange = 0f..0.85f,
                            onValueChange = { darkOverlay = it }
                        )

                        EditorSliderRow(
                            label = "Background Blur",
                            valueText = if (blur < 0.5f) "Off" else "${blur.roundToInt()} px",
                            value = blur,
                            valueRange = 0f..25f,
                            onValueChange = { blur = it }
                        )

                        EditorSliderRow(
                            label = "Key Transparency",
                            valueText = "${(keyTransparency * 100).roundToInt()}%",
                            value = keyTransparency,
                            valueRange = 0f..0.90f,
                            onValueChange = { keyTransparency = it }
                        )

                        EditorSliderRow(
                            label = "Image Brightness",
                            valueText = "${(brightness * 100).roundToInt()}%",
                            value = brightness,
                            valueRange = 0.5f..1.5f,
                            onValueChange = { brightness = it }
                        )
                    }
                }

                // Key & Text Colors Card (fixed clickable Circle swatches with check indicator)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF20242D)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF343943), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Keys & Accent Colors",
                            color = Color(0xFFF2F5FA),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        ColorSwatchRow(
                            title = "Key Text Color",
                            colors = listOf(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.parseColor("#111827"),
                                android.graphics.Color.parseColor("#80BFFF"),
                                android.graphics.Color.parseColor("#FBBF24"),
                                android.graphics.Color.parseColor("#6EE7B7"),
                                android.graphics.Color.parseColor("#FDA4AF")
                            ),
                            selectedColor = keyTextColor,
                            onColorSelected = { keyTextColor = it }
                        )

                        ColorSwatchRow(
                            title = "Key Surface Tint",
                            colors = listOf(
                                android.graphics.Color.parseColor("#292D36"),
                                android.graphics.Color.WHITE,
                                android.graphics.Color.parseColor("#1E293B"),
                                android.graphics.Color.parseColor("#111318"),
                                android.graphics.Color.parseColor("#1E3A5F"),
                                android.graphics.Color.parseColor("#3B2F2F")
                            ),
                            selectedColor = keyBgColor,
                            onColorSelected = { keyBgColor = it }
                        )

                        ColorSwatchRow(
                            title = "Accent Color (Enter & Highlights)",
                            colors = listOf(
                                android.graphics.Color.parseColor("#80BFFF"),
                                android.graphics.Color.parseColor("#6366F1"),
                                android.graphics.Color.parseColor("#10B981"),
                                android.graphics.Color.parseColor("#F43F5E"),
                                android.graphics.Color.parseColor("#F59E0B"),
                                android.graphics.Color.parseColor("#A855F7")
                            ),
                            selectedColor = accentColor,
                            onColorSelected = { accentColor = it }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = Color(0xFFF2F5FA), fontSize = 13.sp)
            Text(valueText, color = Color(0xFF80BFFF), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF80BFFF),
                activeTrackColor = Color(0xFF80BFFF),
                inactiveTrackColor = Color(0xFF343943)
            )
        )
    }
}

@Composable
private fun ColorSwatchRow(
    title: String,
    colors: List<Int>,
    selectedColor: Int,
    onColorSelected: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Color(0xFF929AA8), fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (colorInt in colors) {
                val isSelected = selectedColor == colorInt
                val isLight = KeyboardTheme.isColorLight(colorInt)
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(colorInt))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color(0xFF80BFFF) else Color(0xFF475569),
                            shape = CircleShape
                        )
                        .clickable { onColorSelected(colorInt) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = if (isLight) Color(0xFF111827) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
