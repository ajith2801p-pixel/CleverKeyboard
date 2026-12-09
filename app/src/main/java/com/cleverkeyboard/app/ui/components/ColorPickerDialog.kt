package com.cleverkeyboard.app.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cleverkeyboard.app.data.KeyboardTheme
import com.cleverkeyboard.app.ui.design.*

@Composable
fun ColorPickerDialog(
    title: String,
    initialColorInt: Int,
    onColorSelected: (Int) -> Unit,
    onDismissRequest: () -> Unit
) {
    val initialHsv = remember(initialColorInt) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(initialColorInt, hsv)
        hsv
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexText by remember { mutableStateOf(KeyboardTheme.colorToHex(initialColorInt)) }

    val currentColorInt = remember(hue, saturation, value) {
        AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
    }

    LaunchedEffect(currentColorInt) {
        hexText = KeyboardTheme.colorToHex(currentColorInt)
    }

    val quickColors = remember {
        listOf(
            "#000000", "#121214", "#1C1C1E", "#2C2C2E", "#3A3A3C", "#555555", "#8E8E93",
            "#0A1931", "#1E3A8A", "#2563EB", "#0284C7", "#0F766E", "#00E5FF", "#38BDF8",
            "#064E3B", "#10B981", "#00FF88", "#F59E0B", "#FFD600", "#EA580C", "#FB923C",
            "#7F1D1D", "#DC2626", "#DB2777", "#7C3AED", "#6C63FF", "#E0E0E0", "#FFFFFF"
        )
    }

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(CkRadius.lg),
            color = CkColors.surface,
            border = BorderStroke(1.dp, CkColors.border)
        ) {
            Column(
                modifier = Modifier
                    .padding(CkSpace.lg)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(CkSpace.md)
            ) {
                Text(
                    text = title,
                    style = CkType.screenTitle,
                    color = CkColors.textPrimary
                )

                // Current vs Selected comparison
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Current", style = CkType.meta, color = CkColors.textSecondary)
                        Spacer(modifier = Modifier.height(CkSpace.xs))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(CkRadius.md))
                                .background(Color(initialColorInt))
                                .border(1.dp, CkColors.border, RoundedCornerShape(CkRadius.md))
                        )
                    }

                    Spacer(modifier = Modifier.width(CkSpace.lg))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = CkColors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(CkSpace.lg))

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("New", style = CkType.meta, color = CkColors.textSecondary)
                        Spacer(modifier = Modifier.height(CkSpace.xs))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(CkRadius.md))
                                .background(Color(currentColorInt))
                                .border(2.dp, CkColors.accent, RoundedCornerShape(CkRadius.md))
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(CkSpace.xs)) {
                    ColorSliderRow("Hue", hue, 0f..360f) { hue = it }
                    ColorSliderRow("Saturation", saturation, 0f..1f) { saturation = it }
                    ColorSliderRow("Brightness", value, 0f..1f) { value = it }
                }

                Column(verticalArrangement = Arrangement.spacedBy(CkSpace.sm)) {
                    Text(
                        text = "Swatches",
                        style = CkType.caption.copy(fontWeight = FontWeight.Medium),
                        color = CkColors.textSecondary
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp),
                        horizontalArrangement = Arrangement.spacedBy(CkSpace.sm),
                        verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
                    ) {
                        items(quickColors) { hex ->
                            val swatchColor = AndroidColor.parseColor(hex)
                            val isSelected = swatchColor == currentColorInt
                            val isLight = KeyboardTheme.isColorLight(swatchColor)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(swatchColor))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) CkColors.accent else CkColors.border,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        val newHsv = FloatArray(3)
                                        AndroidColor.colorToHSV(swatchColor, newHsv)
                                        hue = newHsv[0]
                                        saturation = newHsv[1]
                                        value = newHsv[2]
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = if (isLight) Color(0xFF0F172A) else Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                CkTextField(
                    value = hexText,
                    onValueChange = { input ->
                        hexText = input
                        if (input.length == 7 && input.startsWith("#")) {
                            try {
                                val parsed = AndroidColor.parseColor(input)
                                val newHsv = FloatArray(3)
                                AndroidColor.colorToHSV(parsed, newHsv)
                                hue = newHsv[0]
                                saturation = newHsv[1]
                                value = newHsv[2]
                            } catch (_: Exception) {}
                        }
                    },
                    label = "Hex Color"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismissRequest) {
                        Text("Cancel", color = CkColors.textSecondary, style = CkType.supporting)
                    }
                    Spacer(modifier = Modifier.width(CkSpace.sm))
                    CkButton(
                        text = "Apply Color",
                        onClick = { onColorSelected(currentColorInt) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = CkType.caption,
            color = CkColors.textSecondary,
            modifier = Modifier.width(76.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = CkColors.accent,
                activeTrackColor = CkColors.accent,
                inactiveTrackColor = CkColors.border
            )
        )
    }
}
