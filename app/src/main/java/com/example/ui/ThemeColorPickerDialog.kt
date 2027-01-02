package com.example.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CustomThemeStarters
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.argbToColor
import com.example.ui.theme.parseHexRgbToArgb
import com.example.ui.theme.toHexRgb
import com.example.ui.theme.toUnsignedArgb

/**
 * Interactive HSV color picker dialog with hex input and quick swatch palette.
 */
@Composable
fun ThemeColorPickerDialog(
    title: String,
    initialArgb: Long,
    onDismiss: () -> Unit,
    onColorSelected: (Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialArgb.toInt(), it) }
    }
    var hue by remember(initialArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(initialArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialArgb) { mutableFloatStateOf(initialHsv[2]) }
    val currentColor = Color.hsv(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    val currentArgb = currentColor.toUnsignedArgb()
    var hexText by remember(initialArgb) { mutableStateOf(initialArgb.toHexRgb()) }

    fun syncFromArgb(argb: Long) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb.toInt(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
        hexText = argb.toHexRgb()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(currentColor)
                        .border(1.5.dp, colors.outline, CircleShape),
                )
                Text(title, fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Rainbow Hue Bar preview + slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Hue (${hue.toInt()}°)", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                    ) {
                        val rainbow = (0..6).map { i -> Color.hsv(i * 60f, 1f, 1f) }
                        drawRoundRect(
                            brush = Brush.horizontalGradient(rainbow),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    }
                    Slider(
                        value = hue,
                        onValueChange = {
                            hue = it
                            hexText = Color.hsv(hue, sat, value).toUnsignedArgb().toHexRgb()
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(thumbColor = Color.hsv(hue, 1f, 1f)),
                        modifier = Modifier.testTag("color_picker_hue"),
                    )
                }

                // Saturation slider
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text("Saturation (${(sat * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Slider(
                        value = sat,
                        onValueChange = {
                            sat = it
                            hexText = Color.hsv(hue, sat, value).toUnsignedArgb().toHexRgb()
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.testTag("color_picker_sat"),
                    )
                }

                // Brightness slider
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text("Brightness (${(value * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Slider(
                        value = value,
                        onValueChange = {
                            value = it
                            hexText = Color.hsv(hue, sat, value).toUnsignedArgb().toHexRgb()
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.testTag("color_picker_val"),
                    )
                }

                OutlinedTextField(
                    value = hexText,
                    onValueChange = { next ->
                        hexText = next.take(9)
                        parseHexRgbToArgb(next)?.let { parsed ->
                            val hsv = FloatArray(3)
                            AndroidColor.colorToHSV(parsed.toInt(), hsv)
                            hue = hsv[0]
                            sat = hsv[1]
                            value = hsv[2]
                        }
                    },
                    label = { Text("Hex color") },
                    placeholder = { Text("#38BDF8") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("color_picker_hex"),
                )

                // Quick swatches (3 rows x 8 colors)
                val rows = CustomThemeStarters.QUICK_COLORS.chunked(8)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rowColors.forEach { swatch ->
                                val selected = (swatch and 0xFFFFFFL) == (currentArgb and 0xFFFFFFL)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 26.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(argbToColor(swatch))
                                        .border(
                                            width = if (selected) 2.dp else 0.75.dp,
                                            color = if (selected) colors.primary else colors.outline.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(7.dp),
                                        )
                                        .clickable { syncFromArgb(swatch) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onColorSelected(currentArgb) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("color_picker_apply"),
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}
