package app.cleanmeter.target.desktop.ui.overlay.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cleanmeter.target.desktop.model.OverlayAppearance
import app.cleanmeter.target.desktop.model.OverlaySettings
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlin.math.max

private val ClockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
private val Clock12Formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm:ss a", java.util.Locale.US)
private val DateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

private fun OverlayAppearance.TextAlign.asCompose(): TextAlign = when (this) {
    OverlayAppearance.TextAlign.Start -> TextAlign.Start
    OverlayAppearance.TextAlign.Center -> TextAlign.Center
    OverlayAppearance.TextAlign.End -> TextAlign.End
}

@Composable
fun OverlaySurface(
    appearance: OverlayAppearance,
    modifier: Modifier = Modifier,
    shapeIndex: Int = 0,
    content: @Composable () -> Unit,
) {
    val shape = overlayShape(appearance, shapeIndex)
    val backgroundModifier = when (appearance.backgroundStyle) {
        OverlayAppearance.BackgroundStyle.None -> Modifier
        OverlayAppearance.BackgroundStyle.Solid -> Modifier.background(appearance.backgroundColor.asColor(), shape)
        OverlayAppearance.BackgroundStyle.Gradient -> Modifier.background(
            Brush.linearGradient(
                listOf(
                    appearance.backgroundColor.asColor(),
                    appearance.backgroundAccentColor.asColor(),
                )
            ),
            shape,
        )

        OverlayAppearance.BackgroundStyle.Glass -> Modifier.background(
            Brush.linearGradient(
                listOf(
                    appearance.backgroundColor.asColor().copy(alpha = 0.72f),
                    appearance.backgroundAccentColor.asColor().copy(alpha = 0.42f),
                )
            ),
            shape,
        )
    }

    Box(
        modifier = modifier
            .then(
                if (appearance.shadowEnabled) Modifier.shadow(14.dp, shape, clip = false)
                else Modifier
            )
            .clip(shape)
            .then(backgroundModifier)
            .then(
                if (appearance.borderEnabled) {
                    Modifier.border(appearance.borderWidth.dp, appearance.borderColor.asColor(), shape)
                } else {
                    Modifier
                }
            )
            .padding(
                horizontal = scaled(appearance, appearance.tilePaddingHorizontal).dp,
                vertical = scaled(appearance, appearance.tilePaddingVertical).dp,
            )
    ) {
        content()
    }
}

fun overlayShape(appearance: OverlayAppearance, index: Int = 0): Shape {
    val base = when (appearance.tileShape) {
        OverlayAppearance.TileShape.Rounded -> RoundedCornerShape(appearance.cornerRadius.dp)
        OverlayAppearance.TileShape.Pill -> RoundedCornerShape(50)
        OverlayAppearance.TileShape.Square -> RoundedCornerShape(0.dp)
        OverlayAppearance.TileShape.CutCorner -> CutCornerShape(appearance.cornerRadius.dp)
        OverlayAppearance.TileShape.Circle -> CircleShape
        OverlayAppearance.TileShape.Mixed -> null
    }
    if (base != null && !appearance.mixedTileShapes) return base
    val cycle = listOf(
        RoundedCornerShape(appearance.cornerRadius.dp),
        CutCornerShape(appearance.cornerRadius.dp),
        CircleShape,
        RoundedCornerShape(50),
    )
    return cycle[index.coerceAtLeast(0) % cycle.size]
}

@Composable
fun OverlayHeader(
    appearance: OverlayAppearance,
    lowFps: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    val startedAt = remember { System.currentTimeMillis() }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(1_000)
        }
    }

    val scale = appearance.globalScale * appearance.density.scale
    val sessionSeconds = (System.currentTimeMillis() - startedAt) / 1000
    val sessionText = String.format("%02d:%02d", sessionSeconds / 60, sessionSeconds % 60)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .width((3 * scale).dp)
                .height((14 * scale).dp)
                .background(appearance.accentColor.asColor(), RoundedCornerShape(50))
        )
        Text(
            text = appearance.headerTitle.ifBlank { "CLEAN METER" },
            color = appearance.labelColor.asColor(),
            fontSize = (appearance.labelFontSize * scale).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            maxLines = 1,
        )
        if (lowFps) {
            Text(
                text = "LOW FPS",
                color = appearance.criticalColor.asColor(),
                fontSize = (appearance.labelFontSize * scale).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (appearance.showSessionTime) {
            Text(
                text = sessionText,
                color = appearance.labelColor.asColor(),
                fontSize = (appearance.labelFontSize * scale).sp,
                fontFamily = if (appearance.monospaceNumbers) FontFamily.Monospace else FontFamily.Default,
            )
        }
        if (appearance.showDate) {
            Text(
                text = DateFormatter.format(java.time.LocalDate.now()),
                color = appearance.labelColor.asColor(),
                fontSize = (appearance.labelFontSize * scale).sp,
                fontFamily = if (appearance.monospaceNumbers) FontFamily.Monospace else FontFamily.Default,
            )
        }
        if (appearance.showClock) {
            Text(
                text = if (appearance.clock24h) now.format(ClockFormatter) else now.format(Clock12Formatter),
                color = appearance.unitColor.asColor(),
                fontSize = (appearance.labelFontSize * scale).sp,
                fontFamily = if (appearance.monospaceNumbers) FontFamily.Monospace else FontFamily.Default,
            )
        }
    }
}

@Composable
fun MetricTile(
    metric: OverlayMetric,
    settings: OverlaySettings,
    appearance: OverlayAppearance,
    showTileChrome: Boolean,
    modifier: Modifier = Modifier,
    shapeIndex: Int = 0,
) {
    val accent = metric.resolvedColor(appearance)
    val scale = appearance.globalScale * appearance.density.scale
    val shape = overlayShape(appearance, shapeIndex)

    val history = remember(metric.id) { mutableStateListOf<Float>() }
    LaunchedEffect(metric.historyValue) {
        val point = metric.historyValue ?: return@LaunchedEffect
        history.add(point)
        val limit = when (appearance.graphStyle) {
            OverlayAppearance.GraphStyle.Bars -> 24
            else -> 40
        }
        while (history.size > limit) history.removeAt(0)
    }

    val valueStyle = TextStyle(
        color = if (metric.breached) appearance.criticalColor.asColor()
        else appearance.textColor.asColor(),
        fontSize = (appearance.valueFontSize * scale).sp,
        lineHeight = (appearance.valueFontSize * scale * 1.2f).sp,
        fontWeight = appearance.valueWeight.asFontWeight(),
        textAlign = appearance.valueAlign.asCompose(),
        fontFamily = if (appearance.monospaceNumbers) FontFamily.Monospace else FontFamily.Default,
        shadow = if (appearance.valueGlow) {
            Shadow(color = accent.copy(alpha = 0.65f), blurRadius = 10f)
        } else null,
    )
    val circularProgress = appearance.showProgress &&
        settings.progressType == OverlaySettings.ProgressType.Circular
    val barProgress = appearance.showProgress &&
        settings.progressType == OverlaySettings.ProgressType.Bar
    val hasGraph = appearance.graphStyle != OverlayAppearance.GraphStyle.None
    val tileColor = appearance.tileFillColor.asColor()

    Column(
        modifier = modifier
            .graphicsLayer(alpha = appearance.perTileOpacity.coerceIn(0.05f, 1f))
            .then(
                if (showTileChrome && appearance.tileBackgroundEnabled) {
                    Modifier.background(
                        Brush.verticalGradient(
                            listOf(tileColor, tileColor.copy(alpha = tileColor.alpha * 0.45f))
                        ),
                        shape,
                    )
                } else {
                    Modifier
                }
            )
            .then(
                if (showTileChrome && appearance.borderEnabled) {
                    Modifier.border(
                        (appearance.borderWidth * 0.6f).dp.coerceAtLeast(0.5.dp),
                        appearance.borderColor.asColor().copy(alpha = 0.55f),
                        shape,
                    )
                } else {
                    Modifier
                }
            )
            .padding(
                horizontal = scaled(appearance, appearance.tilePaddingHorizontal, 0.75f).dp,
                vertical = scaled(appearance, appearance.tilePaddingVertical, 0.75f).dp,
            )
            .heightIn(min = appearance.estimatedTileHeight(settings.progressType)),
        verticalArrangement = Arrangement.spacedBy((3 * scale).dp),
    ) {
        if (appearance.showLabels || circularProgress) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (
                    appearance.showLabels &&
                    appearance.labelPosition == OverlayAppearance.LabelPosition.Top
                ) {
                    LabelRow(
                        metric = metric,
                        appearance = appearance,
                        accent = accent,
                        scale = scale,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (circularProgress) {
                    if (metric.progress != null) {
                        RingProgress(metric.progress, accent, appearance, scale)
                    } else {
                        Spacer(
                            modifier = Modifier.size((appearance.progressSize * scale).dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = when (appearance.valueAlign) {
                OverlayAppearance.TextAlign.Start -> Arrangement.Start
                OverlayAppearance.TextAlign.Center -> Arrangement.Center
                OverlayAppearance.TextAlign.End -> Arrangement.End
            },
        ) {
            if (
                appearance.showLabels &&
                appearance.labelPosition == OverlayAppearance.LabelPosition.Inline
            ) {
                LabelRow(
                    metric = metric,
                    appearance = appearance,
                    accent = accent,
                    scale = scale,
                    modifier = Modifier.widthIn(max = (72 * scale).dp),
                )
                Spacer(modifier = Modifier.width((6 * scale).dp))
            }

            Text(
                text = metric.value,
                style = valueStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.alignByBaseline(),
            )
            if (appearance.showUnits && metric.unit.isNotBlank()) {
                Text(
                    text = metric.unit,
                    color = appearance.unitColor.asColor().copy(alpha = 0.85f),
                    fontSize = (appearance.unitFontSize * scale).sp,
                    lineHeight = (appearance.unitFontSize * scale * 1.2f).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier
                        .alignByBaseline()
                        .padding(start = (3 * scale).dp),
                )
            }
        }

        metric.secondary?.let { secondary ->
            Text(
                text = secondary,
                color = appearance.labelColor.asColor(),
                fontSize = (appearance.labelFontSize * scale).sp,
                lineHeight = (appearance.labelFontSize * scale * 1.2f).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (barProgress) {
            if (metric.progress != null) {
                BarProgress(metric.progress, accent, appearance, scale)
            } else {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((appearance.progressThickness * scale).dp.coerceAtLeast(2.dp))
                )
            }
        }

        if (hasGraph) {
            Sparkline(
                points = history,
                color = accent,
                style = appearance.graphStyle,
                maxValue = metric.graphMax,
                width = (appearance.graphWidth * scale).dp,
                height = (appearance.graphHeight * scale).dp,
                smoothing = appearance.graphSmoothing,
                baseline = appearance.graphBaseline,
                autoScale = appearance.graphAutoScale,
            )
        }
    }
}

@Composable
private fun LabelRow(
    metric: OverlayMetric,
    appearance: OverlayAppearance,
    accent: Color,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    if (appearance.showLabels) {
        val isArabic = metric.label.any { it.code in 0x0600..0x06FF }
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (appearance.showIcons) {
                Box(
                    modifier = Modifier
                        .size((5 * scale).dp)
                        .background(accent, CircleShape)
                )
                Spacer(modifier = Modifier.width((5 * scale).dp))
            }
            Text(
                text = if (appearance.uppercaseLabels && !isArabic) {
                    metric.label.uppercase()
                } else {
                    metric.label
                },
                color = appearance.labelColor.asColor(),
                fontSize = (appearance.labelFontSize * scale).sp,
                lineHeight = (appearance.labelFontSize * scale * 1.2f).sp,
                fontWeight = FontWeight.Medium,
                textAlign = appearance.labelAlign.asCompose(),
                // Letter spacing breaks the joining of Arabic letters.
                letterSpacing = if (isArabic) 0.sp else 0.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RingProgress(
    progress: Float,
    color: Color,
    appearance: OverlayAppearance,
    scale: Float,
) {
    val size = (appearance.progressSize * scale).dp
    val stroke = appearance.progressThickness.dp
    val background = appearance.borderColor.asColor().copy(alpha = 0.45f)

    Canvas(modifier = Modifier.size(size)) {
        val inset = stroke.toPx() / 2f
        drawArc(
            color = background,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(this.size.width - stroke.toPx(), this.size.height - stroke.toPx()),
            style = Stroke(width = stroke.toPx(), cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(this.size.width - stroke.toPx(), this.size.height - stroke.toPx()),
            style = Stroke(width = stroke.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun BarProgress(
    progress: Float,
    color: Color,
    appearance: OverlayAppearance,
    scale: Float,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height((appearance.progressThickness * scale).dp.coerceAtLeast(2.dp))
            .clip(CircleShape)
            .background(appearance.borderColor.asColor().copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height((appearance.progressThickness * scale).dp.coerceAtLeast(2.dp))
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun Sparkline(
    points: List<Float>,
    color: Color,
    style: OverlayAppearance.GraphStyle,
    maxValue: Float?,
    width: Dp,
    height: Dp,
    smoothing: Float = 0f,
    baseline: Boolean = false,
    autoScale: Boolean = true,
) {
    Canvas(modifier = Modifier.width(width).height(height)) {
        if (points.size < 2) return@Canvas
        val alpha = (1f - smoothing.coerceIn(0f, 0.9f))
        val smoothed = mutableListOf<Float>()
        points.forEachIndexed { index, value ->
            val previous = if (index == 0) value else smoothed[index - 1]
            smoothed += previous * (1f - alpha) + value * alpha
        }
        val ceiling = if (autoScale) maxValue else maxValue ?: 100f
        val top = ceiling?.takeIf { it > 0f } ?: max(1f, smoothed.max())
        val bottom = if (baseline) 0f else (smoothed.minOrNull() ?: 0f).coerceAtLeast(0f)
        val span = (top - bottom).coerceAtLeast(1f)
        val stepX = size.width / (smoothed.size - 1).coerceAtLeast(1)
        val pad = 2f

        fun point(index: Int): Offset {
            val x = index * stepX
            val normalized = ((smoothed[index] - bottom) / span).coerceIn(0f, 1f)
            val y = size.height - pad - normalized * (size.height - pad * 2)
            return Offset(x, y)
        }

        when (style) {
            OverlayAppearance.GraphStyle.Line -> {
                val path = Path()
                smoothed.indices.forEach { index ->
                    val p = point(index)
                    if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, color, style = Stroke(width = 1.6f, cap = StrokeCap.Round))
            }

            OverlayAppearance.GraphStyle.Area -> {
                val path = Path()
                path.moveTo(0f, size.height)
                smoothed.indices.forEach { index ->
                    val p = point(index)
                    path.lineTo(p.x, p.y)
                }
                path.lineTo(size.width, size.height)
                path.close()
                drawPath(
                    path,
                    Brush.verticalGradient(
                        listOf(color.copy(alpha = 0.42f), color.copy(alpha = 0.02f))
                    )
                )
                val line = Path()
                smoothed.indices.forEach { index ->
                    val p = point(index)
                    if (index == 0) line.moveTo(p.x, p.y) else line.lineTo(p.x, p.y)
                }
                drawPath(line, color, style = Stroke(width = 1.4f, cap = StrokeCap.Round))
            }

            OverlayAppearance.GraphStyle.Bars -> {
                val barWidth = size.width / smoothed.size
                smoothed.indices.forEach { index ->
                    val p = point(index)
                    drawRoundRect(
                        color = color.copy(alpha = 0.75f),
                        topLeft = Offset(index * barWidth + barWidth * 0.2f, p.y),
                        size = Size(barWidth * 0.6f, size.height - p.y),
                        cornerRadius = CornerRadius(barWidth * 0.3f),
                    )
                }
            }

            OverlayAppearance.GraphStyle.None -> Unit
        }
    }
}

private fun scaled(appearance: OverlayAppearance, value: Int, factor: Float = 1f): Int =
    (value * appearance.globalScale * appearance.density.scale * factor).toInt().coerceAtLeast(1)
