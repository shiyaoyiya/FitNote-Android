package com.fitnote.app.ui.components

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val RECENT_COLORS_PREFS = "fitnote_color_picker"
private const val RECENT_COLORS_KEY = "recent_template_colors"
private const val MAX_RECENT_COLORS = 8

internal fun loadRecentTemplateColors(context: Context): List<String> {
    val raw = context.getSharedPreferences(RECENT_COLORS_PREFS, Context.MODE_PRIVATE)
        .getString(RECENT_COLORS_KEY, null) ?: return emptyList()
    return raw.split(',').map { it.trim() }.filter { it.matches(Regex("#[0-9A-Fa-f]{6}")) }.take(MAX_RECENT_COLORS)
}

@Composable
internal fun rememberRecentTemplateColors(context: Context): MutableList<String> {
    val list = remember { mutableStateListOf<String>().apply { addAll(loadRecentTemplateColors(context)) } }
    return list
}

internal fun recordRecentTemplateColor(context: Context, list: MutableList<String>, hex: String) {
    val normalized = hex.uppercase()
    list.remove(normalized)
    list.add(0, normalized)
    while (list.size > MAX_RECENT_COLORS) list.removeAt(list.size - 1)
    context.getSharedPreferences(RECENT_COLORS_PREFS, Context.MODE_PRIVATE)
        .edit().putString(RECENT_COLORS_KEY, list.joinToString(",")).apply()
}

internal fun colorToHex(color: Color): String = String.format("#%06X", color.toArgb() and 0xFFFFFF)

private fun hexColor(hex: String): Color = Color(runCatching { AndroidColor.parseColor(hex) }.getOrDefault(AndroidColor.parseColor("#378BFF")))

internal fun hexToHsv(hex: String): Triple<Float, Float, Float> {
    val parsed = runCatching { AndroidColor.parseColor(hex) }.getOrDefault(AndroidColor.parseColor("#378BFF"))
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(parsed, hsv)
    return Triple(hsv[0], hsv[1], hsv[2])
}

/** 颜色选择器（#72）：色相条 + 饱和度/明度盘自由选色 + 推荐 6 色 + 最近使用（本机持久化）。 */
@Composable
fun TemplateColorPicker(
    selectedHex: String,
    recommendedColors: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val recent = rememberRecentTemplateColors(context)
    val colors = MaterialTheme.colorScheme
    val initialHsv = remember(selectedHex) { hexToHsv(selectedHex) }
    var hue by remember { mutableFloatStateOf(initialHsv.first) }
    var sat by remember { mutableFloatStateOf(initialHsv.second) }
    var value by remember { mutableFloatStateOf(initialHsv.third) }
    val preview = Color.hsv(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    val previewHex = colorToHex(preview)
    val motionEnabled = LocalMotionEnabled.current
    var hexEditing by remember { mutableStateOf(false) }
    var hexHadFocus by remember { mutableStateOf(false) }
    var hexInput by remember { mutableStateOf(selectedHex.uppercase()) }
    val hexFocus = remember { FocusRequester() }
    LaunchedEffect(previewHex, hexEditing) { if (!hexEditing) hexInput = previewHex }
    LaunchedEffect(hexEditing) {
        if (hexEditing) {
            // 等输入框真正挂到窗口上再抢焦点，否则亮一下就被 onFocusChanged(false) 关掉。
            delay(60)
            runCatching { hexFocus.requestFocus() }
        } else {
            hexHadFocus = false
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(preview)
                    .border(2.dp, colors.onSurface.copy(alpha = 0.25f), CircleShape)
                    .testTag("template-color-preview")
                    .semantics { contentDescription = "当前颜色 $previewHex" }
            )
            Column {
                Text("实时预览", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                if (hexEditing) {
                    BasicTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() || it in "abcdefABCDEFabcdef" }.take(6).uppercase()
                            hexInput = "#" + digits
                            if (digits.length == 6) {
                                val hsv = hexToHsv("#" + digits)
                                hue = hsv.first; sat = hsv.second; value = hsv.third
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface, fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .width(118.dp)
                            .focusRequester(hexFocus)
                            .onFocusChanged { state ->
                                if (state.isFocused) hexHadFocus = true
                                else if (hexHadFocus && hexEditing) { hexEditing = false }
                            }
                            .testTag("template-color-hex-input"),
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { hexInput = previewHex; hexEditing = true }
                            .padding(horizontal = 2.dp, vertical = 1.dp)
                    ) {
                        Text(
                            previewHex,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("template-color-hex-value"),
                        )
                        Text(
                            "点击色码可自定义修改",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
        // 色相条（0..360）
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        hue = (pos.x / size.width).coerceIn(0f, 1f) * 359.9f
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        hue = (change.position.x / size.width).coerceIn(0f, 1f) * 359.9f
                    }
                }
                .testTag("template-color-hue")
        ) {
            val barColors = (0..12).map { i -> Color.hsv((i * 30f).coerceAtMost(359f), 1f, 1f) }
            drawRect(brush = Brush.horizontalGradient(barColors))
            val x = (hue / 359.9f) * size.width
            drawCircle(Color.White, radius = size.height * 0.36f, center = Offset(x.coerceIn(6f, size.width - 6f), size.height / 2f))
        }
        // 饱和度（横）× 明度（纵）色盘
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(14.dp))
                .pointerInput(hue) {
                    detectTapGestures { pos -> updateSv(pos, size.width.toFloat(), size.height.toFloat()) { s, v -> sat = s; value = v } }
                }
                .pointerInput(hue) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        updateSv(change.position, size.width.toFloat(), size.height.toFloat()) { s, v -> sat = s; value = v }
                    }
                }
                .testTag("template-color-sv")
        ) {
            val pure = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f)
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pure)))
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = Offset(sat * size.width, (1f - value) * size.height),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()),
            )
        }
        ColorSwatchSection(
            title = "推荐颜色",
            colors = recommendedColors,
            selectedHex = selectedHex,
            motionEnabled = motionEnabled,
            testTagPrefix = "template-color-",
            onPick = { hex ->
                val hsv = hexToHsv(hex)
                hue = hsv.first; sat = hsv.second; value = hsv.third
                recordRecentTemplateColor(context, recent, hex)
                onPick(hex)
            }
        )
        if (recent.isNotEmpty()) {
            ColorSwatchSection(
                title = "最近使用",
                colors = recent.toList(),
                selectedHex = selectedHex,
                motionEnabled = motionEnabled,
                testTagPrefix = "template-color-recent-",
                onPick = { hex ->
                    val hsv = hexToHsv(hex)
                    hue = hsv.first; sat = hsv.second; value = hsv.third
                    recordRecentTemplateColor(context, recent, hex)
                    onPick(hex)
                }
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Button(
                onClick = {
                    recordRecentTemplateColor(context, recent, previewHex)
                    onPick(previewHex)
                },
                modifier = Modifier.testTag("template-color-apply"),
            ) { Text("使用此颜色") }
        }
    }
}

private fun updateSv(pos: Offset, w: Float, h: Float, block: (Float, Float) -> Unit) {
    val s = (pos.x / w).coerceIn(0f, 1f)
    val v = (1f - pos.y / h).coerceIn(0f, 1f)
    block(s, v)
}

@Composable
private fun ColorSwatchSection(
    title: String,
    colors: List<String>,
    selectedHex: String,
    motionEnabled: Boolean,
    testTagPrefix: String,
    onPick: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            colors.forEach { hex ->
                val selected = hex.equals(selectedHex, ignoreCase = true)
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.12f else 1f,
                    animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
                    label = "colorSwatchScale",
                )
                val c = hexColor(hex)
                Box(
                    Modifier
                        .size(44.dp)
                        .then(
                            if (motionEnabled) {
                                Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                            } else Modifier
                        )
                        .clip(CircleShape)
                        .then(
                            if (selected) Modifier.border(2.5.dp, scheme.onSurface, CircleShape) else Modifier
                        )
                        .clickable { onPick(hex) }
                        .testTag("$testTagPrefix${hex.removePrefix("#")}")
                        .semantics { contentDescription = "模板颜色 $hex" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(if (selected) 34.dp else 38.dp).background(c, CircleShape))
                    if (selected) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}




