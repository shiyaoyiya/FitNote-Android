package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import com.fitnote.app.domain.SubpartHeatCalculator
import com.fitnote.app.domain.SubpartHeatLevel
import com.fitnote.app.domain.SubpartHeatResult

/**
 * 「部位状态」页的部位概览卡片：正面 / 背面解剖肌肉矢量图，按近 14 天各「子部位」
 * （动作子分类）的有效组数着色（偏少 / 适中 / 充足），与下方「部位压力状态」列表
 * 所用的基线判定相互独立。人体缩小后在两侧留出引线文字标注，注明每块肌肉对应的名称。
 * 肌肉路径来自 MIT 协议的 react-native-body-highlighter，见 [BodyAnatomyData]。
 */
@Composable
fun BodyHeatmapPanel(
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    days: List<DayEntity>,
    dayTemplates: List<DayTemplateEntity>,
    categories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    actionCategories: List<ActionCategoryEntity>,
    actionSubcategories: List<ActionSubcategoryEntity>,
    modifier: Modifier = Modifier
) {
    val heat = rememberBackgroundResult(
        "body-heatmap",
        entries, stages, actions, days, dayTemplates, categories, subcategories,
        actionCategories, actionSubcategories
    ) {
        SubpartHeatCalculator.calculate(
            entries, stages, actions, categories, subcategories,
            actionCategories, actionSubcategories, days, dayTemplates
        )
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = remember(dark) { if (dark) DarkBodyHeatPalette else LightBodyHeatPalette }
    val captionColor = MaterialTheme.colorScheme.onSurfaceVariant

    Panel(modifier.fillMaxWidth().testTag("part-heatmap-panel")) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "部位概览",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "人体各子部位的近 14 天训练量 · 按有效组数着色",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnatomyCanvas(
                heat = heat,
                palette = palette,
                captionColor = captionColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(DESIGN_W / DESIGN_H)
                    .testTag("part-heatmap-figures")
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LegendItem("偏少", palette.low.first())
                LegendItem("适中", palette.normal.first())
                LegendItem("充足", palette.high.first())
                LegendItem("未练", palette.baseFill)
            }
            Text(
                "按近 14 天各子部位有效组数分档：1–6 组偏少 · 7–15 组适中 · ≥16 组充足；与下方「部位压力状态」相互独立，未映射肌群显示为未练",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Drawing
// ---------------------------------------------------------------------------------------------

/** 裁剪视口：只框住人体，去掉资源四周的大片留白（640 × 1280，正好 1:2）。 */
private const val CROP_LEFT = 40f
private const val CROP_TOP = 80f
private const val CROP_WIDTH = 640f
private const val CROP_HEIGHT = 1280f

/** 整块画布的设计坐标系（安卓手机上约等于 dp）：宽 324，高 238。 */
private const val DESIGN_W = 324f
private const val DESIGN_H = 232f
private const val FIG_TOP = 8f
private const val FIG_H = 192f
private const val FIG_W = 96f
private const val FRONT_FIG_LEFT = 38f
private const val BACK_FIG_LEFT = 183f
private const val ANATOMY_UNIT = FIG_W / CROP_WIDTH // dp / 解剖坐标单位
private const val CAPTION_Y = 216f

private val SeamStroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val OutlineStroke = Stroke(width = 5.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private data class BodyHeatPalette(
    val baseFill: Color,
    val outline: Color,
    val seam: Color,
    val low: List<Color>,
    val normal: List<Color>,
    val high: List<Color>
)

private val DarkBodyHeatPalette = BodyHeatPalette(
    baseFill = Color(0xFF2C3544),
    outline = Color(0xFF9AA9BF),
    seam = Color(0xFF0D1118),
    low = listOf(Color(0xFF74AAFF), Color(0xFF3F7DE6)),
    normal = listOf(Color(0xFF3AD6B4), Color(0xFF1CA98C)),
    high = listOf(Color(0xFFFF8A66), Color(0xFFEC5B3B))
)

private val LightBodyHeatPalette = BodyHeatPalette(
    baseFill = Color(0xFFDCE4EF),
    outline = Color(0xFF7B8AA0),
    seam = Color(0xFFF7FAFE),
    low = listOf(Color(0xFF5B97F7), Color(0xFF2F6EDD)),
    normal = listOf(Color(0xFF22BE9D), Color(0xFF0E9379)),
    high = listOf(Color(0xFFF0764F), Color(0xFFD94E2C))
)

private fun SubpartHeatResult?.heatLevel(subpartId: String?): SubpartHeatLevel {
    val result = this ?: return SubpartHeatLevel.NONE
    val id = subpartId ?: return SubpartHeatLevel.NONE
    return result.levelFor(id)
}

private fun BodyHeatPalette.fillFor(level: SubpartHeatLevel): Brush = when (level) {
    SubpartHeatLevel.LIGHT -> Brush.verticalGradient(low, startY = 240f, endY = 1330f)
    SubpartHeatLevel.MODERATE -> Brush.verticalGradient(normal, startY = 240f, endY = 1330f)
    SubpartHeatLevel.HIGH -> Brush.verticalGradient(high, startY = 240f, endY = 1330f)
    SubpartHeatLevel.NONE -> SolidColor(baseFill)
}

private fun BodyHeatPalette.accentFor(level: SubpartHeatLevel): Color = when (level) {
    SubpartHeatLevel.LIGHT -> low.first()
    SubpartHeatLevel.MODERATE -> normal.first()
    SubpartHeatLevel.HIGH -> high.first()
    SubpartHeatLevel.NONE -> outline
}

private fun rectPath(left: Float, top: Float, right: Float, bottom: Float): Path = Path().apply {
    moveTo(left, top)
    lineTo(right, top)
    lineTo(right, bottom)
    lineTo(left, bottom)
    close()
}

private fun polygonPath(vararg points: Pair<Float, Float>): Path = Path().apply {
    points.forEachIndexed { index, (x, y) ->
        if (index == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

// 以下裁剪路径与解剖路径使用同一套原始解剖坐标（未减去裁剪偏移）。

/**
 * 正面胸大肌在资源里每侧一整块，按上 / 下切成「上胸」「中下胸」：
 * 锁骨部取上方约 40%，胸肋部取余下部分。
 */
private val chestUpperClip: Path = rectPath(180f, 200f, 580f, 364f)
private val chestLowerClip: Path = rectPath(180f, 364f, 580f, 484f)

/**
 * 正面三角肌在资源里每侧一整块肩帽：靠胸骨侧（内侧）为「前束」，
 * 外侧肩峰侧为「中束」。分界线从肩峰上缘斜向内下方。
 */
private val frontDeltAnteriorLeftClip: Path =
    polygonPath(243f to 290f, 380f to 290f, 380f to 410f, 221f to 410f)
private val frontDeltLateralLeftClip: Path =
    polygonPath(100f to 290f, 243f to 290f, 221f to 410f, 100f to 410f)
private val frontDeltAnteriorRightClip: Path =
    polygonPath(380f to 290f, 485f to 290f, 507f to 410f, 380f to 410f)
private val frontDeltLateralRightClip: Path =
    polygonPath(485f to 290f, 620f to 290f, 620f to 410f, 507f to 410f)

private val UnpaintedPieces = listOf(PaintPiece(null))

/** 一块肌肉路径要涂的子部位；带 [clip] 时只在裁剪区域内上色。 */
private data class PaintPiece(val subpartId: String?, val clip: Path? = null)

/** 正面每个肌肉路径的子部位映射（index 仅三角肌左右侧不同）。 */
private fun frontPieces(slug: String, index: Int): List<PaintPiece> = when (slug) {
    "chest" -> listOf(
        PaintPiece("chest:upper_chest", chestUpperClip),
        PaintPiece("chest:mid_lower_chest", chestLowerClip)
    )
    "abs" -> listOf(PaintPiece("abs:abs"))
    "biceps" -> listOf(PaintPiece("arms:biceps"))
    "triceps" -> listOf(PaintPiece("arms:triceps"))
    "trapezius" -> listOf(PaintPiece("back:upper_traps"))
    "adductors" -> listOf(PaintPiece("legs:adductors"))
    "deltoids" -> if (index == 0) {
        listOf(
            PaintPiece("shoulders:front_delt", frontDeltAnteriorLeftClip),
            PaintPiece("shoulders:side_delt", frontDeltLateralLeftClip)
        )
    } else {
        listOf(
            PaintPiece("shoulders:front_delt", frontDeltAnteriorRightClip),
            PaintPiece("shoulders:side_delt", frontDeltLateralRightClip)
        )
    }
    "quadriceps" -> listOf(PaintPiece("legs:quads"))
    "calves" -> listOf(PaintPiece("legs:calves"))
    else -> UnpaintedPieces
}

/**
 * 背面每个肌肉路径的子部位映射：
 * - 斜方肌：颈侧区块为「上斜方」，整片斜方肌叶形区块全部为「中下斜方」（按图案区块，不切坐标）；
 * - upper-back（每侧 3 条）：大块背阔肌、月牙形大圆肌，上三角（冈下肌）不映射；
 * - triceps：整块三头（长头 + 外侧头合并展示）；
 * - lower-back（每侧 2 条）：靠中线的竖脊肌，外侧块不映射；
 * - 臀大肌 / 腘绳肌 / 小腿 / 内收肌按各自子部位整块映射。
 */
private fun backPieces(slug: String, index: Int): List<PaintPiece> = when (slug) {
    "neck" -> listOf(PaintPiece("back:upper_traps"))
    "trapezius" -> listOf(PaintPiece("back:mid_lower_traps"))
    "deltoids" -> listOf(PaintPiece("shoulders:rear_delt"))
    "upper-back" -> when (index) {
        1, 5 -> listOf(PaintPiece("back:lats"))
        2, 4 -> listOf(PaintPiece("back:teres_major"))
        else -> UnpaintedPieces
    }
    "triceps" -> listOf(PaintPiece("arms:triceps"))
    "lower-back" -> when (index) {
        1, 2 -> listOf(PaintPiece("back:erector_spinae"))
        else -> UnpaintedPieces
    }
    "gluteal" -> listOf(PaintPiece("legs:glutes"))
    "hamstring" -> listOf(PaintPiece("legs:hamstrings"))
    "calves" -> listOf(PaintPiece("legs:calves"))
    "adductors" -> listOf(PaintPiece("legs:adductors"))
    else -> UnpaintedPieces
}

private class ParsedPart(val slug: String, val paths: List<Path>)

private class ParsedFigure(val parts: List<ParsedPart>, val outline: List<Path>)

private fun parseFigure(parts: List<AnatomyPart>, outline: List<String>): ParsedFigure {
    val parser = PathParser()
    return ParsedFigure(
        parts = parts.map { part ->
            ParsedPart(part.slug, part.paths.map { parser.parsePathString(it).toPath() })
        },
        outline = outline.map { parser.parsePathString(it).toPath() }
    )
}

private val frontFigure: ParsedFigure by lazy {
    parseFigure(BodyAnatomyData.frontParts, BodyAnatomyData.frontOutline)
}

private val backFigure: ParsedFigure by lazy {
    parseFigure(BodyAnatomyData.backParts, BodyAnatomyData.backOutline)
}

/**
 * 在后台线程预热两份人体矢量路径的解析（75KB 路径字符串），避免第一次画「部位概览」
 * 时才在主线程解析造成掉帧。
 */
internal fun warmUpBodyAnatomy() {
    frontFigure
    backFigure
}

private enum class AnatomySide { FRONT, BACK }

/**
 * 引线标注：[anchor] 为解剖坐标（背面已叠加 +724 偏移），[labelX] 为文字贴边设计坐标
 * （[alignEnd] = true 时是文字右边缘，否则是左边缘），[labelY] 为文字垂直中心；
 * [subpartId] 与热力图区域同源（同一子部位等级决定文字颜色），null 表示该肌群不上图（灰字）。
 */
private data class MuscleLabel(
    val text: String,
    val anchor: Offset,
    val labelX: Float,
    val labelY: Float,
    val alignEnd: Boolean,
    val subpartId: String?
)

private val FrontLeftLabels = listOf(
    MuscleLabel("上胸", Offset(296f, 340f), 34f, 44f, alignEnd = true, subpartId = "chest:upper_chest"),
    MuscleLabel("中下胸", Offset(302f, 402f), 34f, 60f, alignEnd = true, subpartId = "chest:mid_lower_chest"),
    MuscleLabel("二头", Offset(208f, 452f), 34f, 77f, alignEnd = true, subpartId = "arms:biceps"),
    MuscleLabel("腹部", Offset(332f, 555f), 34f, 94f, alignEnd = true, subpartId = "abs:abs"),
    MuscleLabel("内收肌", Offset(318f, 740f), 34f, 108f, alignEnd = true, subpartId = "legs:adductors"),
    MuscleLabel("股四头肌", Offset(276f, 800f), 34f, 123f, alignEnd = true, subpartId = "legs:quads")
)

private val FrontRightLabels = listOf(
    MuscleLabel("前束", Offset(486f, 340f), 140f, 44f, alignEnd = false, subpartId = "shoulders:front_delt"),
    MuscleLabel("中束", Offset(515f, 352f), 140f, 60f, alignEnd = false, subpartId = "shoulders:side_delt"),
    MuscleLabel("小臂", Offset(575f, 620f), 140f, 88f, alignEnd = false, subpartId = null)
)

private val BackLeftLabels = listOf(
    MuscleLabel("三头", Offset(940f, 482f), 179f, 84f, alignEnd = true, subpartId = "arms:triceps"),
    MuscleLabel("竖脊肌", Offset(1045f, 560f), 179f, 110f, alignEnd = true, subpartId = "back:erector_spinae")
)

private val BackRightLabels = listOf(
    MuscleLabel("上斜方", Offset(1103f, 268f), 285f, 36f, alignEnd = false, subpartId = "back:upper_traps"),
    MuscleLabel("后束", Offset(1219f, 352f), 285f, 56f, alignEnd = false, subpartId = "shoulders:rear_delt"),
    MuscleLabel("大圆肌", Offset(1185f, 390f), 285f, 72f, alignEnd = false, subpartId = "back:teres_major"),
    MuscleLabel("中下斜方", Offset(1102f, 418f), 285f, 88f, alignEnd = false, subpartId = "back:mid_lower_traps"),
    MuscleLabel("背阔肌", Offset(1150f, 495f), 285f, 104f, alignEnd = false, subpartId = "back:lats"),
    MuscleLabel("臀大肌", Offset(1146f, 702f), 285f, 120f, alignEnd = false, subpartId = "legs:glutes"),
    MuscleLabel("腘绳肌", Offset(1146f, 850f), 285f, 134f, alignEnd = false, subpartId = "legs:hamstrings"),
    MuscleLabel("小腿", Offset(1141f, 1058f), 285f, 160f, alignEnd = false, subpartId = "legs:calves")
)

private fun anatomyX(side: AnatomySide, anatomyX: Float): Float = when (side) {
    AnatomySide.FRONT -> FRONT_FIG_LEFT + (anatomyX - CROP_LEFT) * ANATOMY_UNIT
    AnatomySide.BACK -> BACK_FIG_LEFT + (anatomyX - BodyAnatomyData.BACK_OFFSET_X - CROP_LEFT) * ANATOMY_UNIT
}

private fun anatomyY(anatomyY: Float): Float = FIG_TOP + (anatomyY - CROP_TOP) * ANATOMY_UNIT

@Composable
private fun AnatomyCanvas(
    heat: SubpartHeatResult?,
    palette: BodyHeatPalette,
    captionColor: Color,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val localDensity = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val renderMutex = remember { Mutex() }
    // 整张解剖图先离屏画进一张位图，热力图与配色不变就只画一次；之后每帧只贴这一张图。
    // 位图改为在 Dispatchers.Default 上绘制：60+ 条肌肉路径裁剪填充 + 30 多个文字测量不再占用主线程，
    // 首次进入「部位状态」或数据刷新时不会因此掉一帧；画完后主线程只 drawImage。
    val bitmap by produceState<ImageBitmap?>(
        initialValue = null,
        heat,
        palette,
        captionColor,
        canvasSize,
        localDensity,
        layoutDirection
    ) {
        val width = canvasSize.width
        val height = canvasSize.height
        if (width <= 0 || height <= 0 || heat == null) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            renderMutex.withLock {
                val rendered = ImageBitmap(width, height)
                val canvas = androidx.compose.ui.graphics.Canvas(rendered)
                val renderSize = androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat())
                CanvasDrawScope().draw(localDensity, layoutDirection, canvas, renderSize) {
                    val f = size.width / DESIGN_W
                    drawAnatomyFigure(
                        side = AnatomySide.FRONT,
                        heat = heat,
                        palette = palette,
                        figureLeftDp = FRONT_FIG_LEFT,
                        f = f
                    )
                    drawAnatomyFigure(
                        side = AnatomySide.BACK,
                        heat = heat,
                        palette = palette,
                        figureLeftDp = BACK_FIG_LEFT,
                        f = f
                    )
                    drawMuscleLabels(FrontLeftLabels, AnatomySide.FRONT, heat, palette, textMeasurer, f)
                    drawMuscleLabels(FrontRightLabels, AnatomySide.FRONT, heat, palette, textMeasurer, f)
                    drawMuscleLabels(BackLeftLabels, AnatomySide.BACK, heat, palette, textMeasurer, f)
                    drawMuscleLabels(BackRightLabels, AnatomySide.BACK, heat, palette, textMeasurer, f)

                    val captionStyle = TextStyle(
                        fontSize = (9.5f * f / (density * fontScale)).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = captionColor
                    )
                    drawCenteredCaption(
                        "正面",
                        anatomyX(AnatomySide.FRONT, 360f),
                        captionStyle,
                        textMeasurer,
                        f
                    )
                    drawCenteredCaption(
                        "背面",
                        anatomyX(AnatomySide.BACK, BodyAnatomyData.BACK_OFFSET_X + 360f),
                        captionStyle,
                        textMeasurer,
                        f
                    )
                }
                rendered
            }
        }
    }
    Spacer(
        modifier
            .onSizeChanged { canvasSize = it }
            .drawBehind {
                bitmap?.let { drawImage(it) }
            }
    )
}

private fun DrawScope.drawCenteredCaption(
    text: String,
    centerXDp: Float,
    style: TextStyle,
    textMeasurer: TextMeasurer,
    f: Float
) {
    val layout = textMeasurer.measure(AnnotatedString(text), style)
    drawText(
        layout,
        topLeft = Offset(
            centerXDp * f - layout.size.width / 2f,
            CAPTION_Y * f - layout.size.height / 2f
        )
    )
}

private fun DrawScope.drawAnatomyFigure(
    side: AnatomySide,
    heat: SubpartHeatResult?,
    palette: BodyHeatPalette,
    figureLeftDp: Float,
    f: Float
) {
    val figure = if (side == AnatomySide.FRONT) frontFigure else backFigure
    val originX = if (side == AnatomySide.FRONT) {
        CROP_LEFT
    } else {
        BodyAnatomyData.BACK_OFFSET_X + CROP_LEFT
    }
    val scalePx = f * ANATOMY_UNIT
    withTransform({
        translate(left = figureLeftDp * f, top = FIG_TOP * f)
        scale(scalePx, scalePx, pivot = Offset.Zero)
        translate(left = -originX, top = -CROP_TOP)
    }) {
        figure.parts.forEach { part ->
            part.paths.forEachIndexed { index, path ->
                val pieces = when (side) {
                    AnatomySide.FRONT -> frontPieces(part.slug, index)
                    AnatomySide.BACK -> backPieces(part.slug, index)
                }
                drawPath(path, palette.fillFor(heat.heatLevel(pieces.firstOrNull()?.subpartId)))
                pieces.forEach { piece ->
                    val clip = piece.clip
                    if (clip != null) {
                        clipPath(clip) {
                            drawPath(path, palette.fillFor(heat.heatLevel(piece.subpartId)))
                        }
                    } else if (piece.subpartId != null) {
                        drawPath(path, palette.fillFor(heat.heatLevel(piece.subpartId)))
                    }
                }
                drawPath(path, palette.seam, style = SeamStroke)
            }
        }
        figure.outline.forEach { path ->
            drawPath(path, palette.outline, style = OutlineStroke)
        }
    }
}

private fun DrawScope.drawMuscleLabels(
    labels: List<MuscleLabel>,
    side: AnatomySide,
    heat: SubpartHeatResult?,
    palette: BodyHeatPalette,
    textMeasurer: TextMeasurer,
    f: Float
) {
    val fontSizePx = 8.4f * f
    val leaderStroke = 0.75f * f
    val stubDp = 4.5f
    labels.forEach { label ->
        val accent = palette.accentFor(heat.heatLevel(label.subpartId))
        val style = TextStyle(
            fontSize = (fontSizePx / (density * fontScale)).sp,
            fontWeight = FontWeight.Medium,
            color = accent
        )
        val layout = textMeasurer.measure(AnnotatedString(label.text), style)
        val edgeXPx = label.labelX * f
        val labelLeftPx = if (label.alignEnd) edgeXPx - layout.size.width else edgeXPx
        val centerYPx = label.labelY * f
        drawText(
            layout,
            topLeft = Offset(labelLeftPx, centerYPx - layout.size.height / 2f)
        )

        val anchorPx = Offset(anatomyX(side, label.anchor.x) * f, anatomyY(label.anchor.y) * f)
        val stubEndPx = Offset(edgeXPx + (if (label.alignEnd) stubDp else -stubDp) * f, centerYPx)
        val lineColor = accent.copy(alpha = 0.82f)
        drawLine(
            color = lineColor,
            start = Offset(edgeXPx, centerYPx),
            end = stubEndPx,
            strokeWidth = leaderStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = lineColor,
            start = stubEndPx,
            end = anchorPx,
            strokeWidth = leaderStroke,
            cap = StrokeCap.Round
        )
        drawCircle(color = accent, radius = 1.6f * f, center = anchorPx)
    }
}