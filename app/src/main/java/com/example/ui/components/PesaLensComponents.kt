package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.ai.AiExplanationState
import com.example.domain.engine.ForecastPoint
import com.example.domain.engine.MonthlyCashFlowPoint
import com.example.ui.theme.MoneyBodyStyle
import com.example.ui.theme.MoneyDisplayStyle
import com.example.ui.theme.MoneyTitleStyle
import com.example.ui.theme.PesaLensThemeTokens

@Composable
fun KenyanFlagRibbon(
    modifier: Modifier = Modifier,
    height: Dp = 3.dp
) {
    val glass = PesaLensThemeTokens.glass
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        val blackW = w * 0.30f
        val fimbW = w * 0.04f
        val redW = w * 0.32f
        val greenW = w - (blackW + fimbW * 2f + redW)

        var x = 0f
        drawRect(color = glass.flagBlack, topLeft = Offset(x, 0f), size = Size(blackW, h))
        x += blackW
        drawRect(color = glass.flagWhite.copy(alpha = 0.88f), topLeft = Offset(x, 0f), size = Size(fimbW, h))
        x += fimbW
        drawRect(color = glass.flagRed, topLeft = Offset(x, 0f), size = Size(redW, h))
        x += redW
        drawRect(color = glass.flagWhite.copy(alpha = 0.88f), topLeft = Offset(x, 0f), size = Size(fimbW, h))
        x += fimbW
        drawRect(color = glass.flagGreen, topLeft = Offset(x, 0f), size = Size(greenW.coerceAtLeast(0f), h))
    }
}

fun Modifier.drawMaasaiShieldWatermark(
    ivoryColor: Color,
    crimsonColor: Color,
    emeraldColor: Color,
    alpha: Float = 0.12f,
    centerFractionX: Float = 0.85f,
    centerFractionY: Float = 0.54f,
    scaleFraction: Float = 0.62f
): Modifier = this.drawWithCache {
    val minDim = minOf(size.width, size.height)
    val shieldH = (minDim * scaleFraction).coerceAtLeast(24f)
    val shieldW = shieldH * 0.60f
    val cx = size.width * centerFractionX
    val cy = size.height * centerFractionY
    val halfH = shieldH * 0.5f
    val halfW = shieldW * 0.5f

    val outerPath = Path().apply {
        moveTo(cx, cy - halfH)
        cubicTo(
            cx + halfW * 1.08f, cy - halfH * 0.42f,
            cx + halfW * 1.08f, cy + halfH * 0.42f,
            cx, cy + halfH
        )
        cubicTo(
            cx - halfW * 1.08f, cy + halfH * 0.42f,
            cx - halfW * 1.08f, cy - halfH * 0.42f,
            cx, cy - halfH
        )
        close()
    }

    val innerBossPath = Path().apply {
        val bh = halfH * 0.48f
        val bw = halfW * 0.42f
        moveTo(cx, cy - bh)
        cubicTo(cx + bw, cy - bh * 0.4f, cx + bw, cy + bh * 0.4f, cx, cy + bh)
        cubicTo(cx - bw, cy + bh * 0.4f, cx - bw, cy - bh * 0.4f, cx, cy - bh)
        close()
    }

    val spearSpanX = halfW * 1.25f
    val spearSpanY = halfH * 1.15f
    val strokeW = (shieldH * 0.022f).coerceIn(1.2f, 3.2f)

    onDrawBehind {
        // Crossed Maasai spears behind the shield
        drawLine(
            color = ivoryColor.copy(alpha = alpha * 0.72f),
            start = Offset(cx - spearSpanX, cy + spearSpanY),
            end = Offset(cx + spearSpanX, cy - spearSpanY),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawLine(
            color = ivoryColor.copy(alpha = alpha * 0.72f),
            start = Offset(cx - spearSpanX, cy - spearSpanY),
            end = Offset(cx + spearSpanX, cy + spearSpanY),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )

        // Shield silhouette fill & crisp outline
        drawPath(
            path = outerPath,
            color = crimsonColor.copy(alpha = alpha * 0.42f)
        )
        drawPath(
            path = outerPath,
            color = ivoryColor.copy(alpha = alpha),
            style = Stroke(width = strokeW)
        )

        // Central spine & inner geometric boss
        drawLine(
            color = emeraldColor.copy(alpha = alpha * 0.95f),
            start = Offset(cx, cy - halfH * 0.88f),
            end = Offset(cx, cy + halfH * 0.88f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawPath(
            path = innerBossPath,
            color = ivoryColor.copy(alpha = alpha * 0.85f),
            style = Stroke(width = strokeW * 0.85f)
        )
    }
}

@Composable
fun AmbientGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val glass = PesaLensThemeTokens.glass

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val baseBrush = Brush.verticalGradient(
                    colors = listOf(glass.canvasTop, bgColor, glass.canvasBottom)
                )
                val c1 = Offset(w * 0.14f, h * 0.14f)
                val r1 = maxOf(w, h) * 0.62f
                val bloom1 = Brush.radialGradient(
                    colors = listOf(glass.ambientTopStart, Color.Transparent),
                    center = c1,
                    radius = r1.coerceAtLeast(1f)
                )
                val c2 = Offset(w * 0.90f, h * 0.22f)
                val r2 = maxOf(w, h) * 0.48f
                val bloom2 = Brush.radialGradient(
                    colors = listOf(glass.ambientTopEnd, Color.Transparent),
                    center = c2,
                    radius = r2.coerceAtLeast(1f)
                )
                val c3 = Offset(w * 0.48f, h * 0.88f)
                val r3 = maxOf(w, h) * 0.58f
                val bloom3 = Brush.radialGradient(
                    colors = listOf(glass.ambientBottomCenter, Color.Transparent),
                    center = c3,
                    radius = r3.coerceAtLeast(1f)
                )
                onDrawBehind {
                    drawRect(brush = baseBrush)
                    drawCircle(brush = bloom1, radius = r1, center = c1)
                    drawCircle(brush = bloom2, radius = r2, center = c2)
                    drawCircle(brush = bloom3, radius = r3, center = c3)
                }
            }
            .drawMaasaiShieldWatermark(
                ivoryColor = glass.flagWhite,
                crimsonColor = glass.flagRed,
                emeraldColor = glass.flagGreen,
                alpha = 0.045f,
                centerFractionX = 0.86f,
                centerFractionY = 0.78f,
                scaleFraction = 0.46f
            ),
        content = content
    )
}

@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    containerColor: Color = PesaLensThemeTokens.glass.glassSurface,
    contentColor: Color = Color.Unspecified,
    borderColor: Color = PesaLensThemeTokens.glass.glassRimBorder,
    gradientColors: List<Color>? = null,
    showKenyanRibbon: Boolean = false,
    showShieldWatermark: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    val shape = MaterialTheme.shapes.medium
    val resolvedContentColor = contentColor.takeOrElse {
        if (gradientColors != null && gradientColors.size >= 2) {
            glass.heroInk
        } else {
            MaterialTheme.colorScheme.contentColorFor(containerColor)
                .takeOrElse { MaterialTheme.colorScheme.onSurface }
        }
    }
    val borderBrush = remember(borderColor) {
        Brush.linearGradient(
            colors = listOf(
                borderColor,
                borderColor.copy(alpha = (borderColor.alpha * 0.55f).coerceIn(0.10f, 1f)),
                borderColor.copy(alpha = (borderColor.alpha * 0.30f).coerceIn(0.06f, 1f))
            )
        )
    }
    val sheenBrush = remember(glass.glassSheen) {
        Brush.linearGradient(
            colors = listOf(
                glass.glassSheen,
                Color.Transparent,
                Color.Transparent
            )
        )
    }
    val baseFillModifier = if (gradientColors != null && gradientColors.size >= 2) {
        val fillBrush = remember(gradientColors) { Brush.linearGradient(gradientColors) }
        Modifier.background(fillBrush)
    } else {
        Modifier.background(containerColor)
    }
    val watermarkModifier = if (showShieldWatermark) {
        Modifier.drawMaasaiShieldWatermark(
            ivoryColor = glass.flagWhite,
            crimsonColor = glass.flagRed,
            emeraldColor = glass.flagGreen,
            alpha = 0.14f,
            centerFractionX = 0.86f,
            centerFractionY = 0.50f,
            scaleFraction = 0.72f
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(baseFillModifier)
            .background(sheenBrush)
            .then(watermarkModifier)
            .border(BorderStroke(1.dp, borderBrush), shape)
    ) {
        if (showKenyanRibbon) {
            KenyanFlagRibbon(
                modifier = Modifier.align(Alignment.TopCenter),
                height = 3.5.dp
            )
        }
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (showKenyanRibbon) 18.dp else 16.dp,
                        bottom = 16.dp
                    ),
                content = content
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
    contentColor: Color = MaterialTheme.colorScheme.onTertiaryContainer,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(0.75.dp, contentColor.copy(alpha = 0.25f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MoneyAmountText(
    formatted: String,
    isDisplay: Boolean = false,
    isTitle: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Text(
        text = formatted,
        style = when {
            isDisplay -> MoneyDisplayStyle
            isTitle -> MoneyTitleStyle
            else -> MoneyBodyStyle
        },
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
fun CashFlowBarChart(
    points: List<MonthlyCashFlowPoint>,
    modifier: Modifier = Modifier
) {
    val glass = PesaLensThemeTokens.glass
    val incomeColor = glass.positive
    val expenseColor = glass.crimsonAccent
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = incomeColor, label = "Income")
            LegendDot(color = expenseColor, label = "Expenditure")
        }
        Spacer(Modifier.height(12.dp))

        val maxVal = points.maxOfOrNull { maxOf(it.income, it.expenditure) }?.coerceAtLeast(1.0) ?: 1.0

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(134.dp)
        ) {
            val w = size.width
            val h = size.height
            drawLine(gridColor.copy(alpha = 0.7f), Offset(0f, h), Offset(w, h), strokeWidth = 2f)
            drawLine(gridColor.copy(alpha = 0.4f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)

            if (points.isNotEmpty()) {
                val groupWidth = w / points.size
                val barWidth = (groupWidth * 0.28f).coerceAtLeast(10f)
                val radius = CornerRadius(6f, 6f)
                points.forEachIndexed { idx, pt ->
                    val centerX = groupWidth * idx + groupWidth / 2f
                    val incH = ((pt.income / maxVal) * (h - 12f)).toFloat().coerceAtLeast(4f)
                    val expH = ((pt.expenditure / maxVal) * (h - 12f)).toFloat().coerceAtLeast(4f)

                    drawRoundRect(
                        color = incomeColor,
                        topLeft = Offset(centerX - barWidth - 3f, h - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = expenseColor,
                        topLeft = Offset(centerX + 3f, h - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = radius
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.monthLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ForecastTrajectoryChart(
    points: List<ForecastPoint>,
    modifier: Modifier = Modifier
) {
    val glass = PesaLensThemeTokens.glass
    val bestColor = glass.positive
    val expectedColor = glass.ivoryAccent
    val adverseColor = glass.crimsonAccent
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LegendDot(color = bestColor, label = "Best")
            LegendDot(color = expectedColor, label = "Expected")
            LegendDot(color = adverseColor, label = "Adverse")
        }
        Spacer(Modifier.height(10.dp))

        if (points.size >= 2) {
            val minVal = minOf(0.0, points.minOf { minOf(it.adverseBalance, it.expectedBalance, it.bestCaseBalance) })
            val maxVal = maxOf(1.0, points.maxOf { maxOf(it.bestCaseBalance, it.expectedBalance, it.adverseBalance) })
            val span = (maxVal - minVal).coerceAtLeast(1.0)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                val w = size.width
                val h = size.height
                fun yFor(v: Double): Float = (h - ((v - minVal) / span) * (h - 16f) - 8f).toFloat()

                val zeroY = yFor(0.0)
                drawLine(
                    color = glass.negative.copy(alpha = 0.38f),
                    start = Offset(0f, zeroY),
                    end = Offset(w, zeroY),
                    strokeWidth = 2f
                )
                drawLine(gridColor.copy(alpha = 0.65f), Offset(0f, h - 2f), Offset(w, h - 2f), strokeWidth = 1.5f)

                fun drawLineSeries(color: Color, selector: (ForecastPoint) -> Double) {
                    val path = Path()
                    points.forEachIndexed { idx, pt ->
                        val x = (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * w
                        val y = yFor(selector(pt))
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        drawCircle(color = color, radius = 6.5f, center = Offset(x, y))
                    }
                    drawPath(path, color = color, style = Stroke(width = 5f, cap = StrokeCap.Round))
                }

                drawLineSeries(adverseColor) { it.adverseBalance }
                drawLineSeries(expectedColor) { it.expectedBalance }
                drawLineSeries(bestColor) { it.bestCaseBalance }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                points.forEach { pt ->
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AiExplanationPanel(
    state: AiExplanationState,
    title: String = "Gemini Financial Clarity",
    modifier: Modifier = Modifier
) {
    val glass = PesaLensThemeTokens.glass
    AnimatedVisibility(visible = state !is AiExplanationState.Idle) {
        EditorialCard(
            modifier = modifier,
            containerColor = glass.glassSurface,
            borderColor = glass.glassRimBorder
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Gemini AI Explanation",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge(
                    text = "Hydrogen • Free",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Spacer(Modifier.height(8.dp))
            when (state) {
                is AiExplanationState.Idle -> Unit
                is AiExplanationState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Streaming free-tier Gemini analysis...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is AiExplanationState.Streaming -> {
                    Text(
                        text = state.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                is AiExplanationState.Success -> {
                    Text(
                        text = state.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Grounded strictly in PesaLens deterministic math.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is AiExplanationState.Error -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "AI Error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
