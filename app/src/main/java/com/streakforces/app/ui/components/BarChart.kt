package com.streakforces.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One bar. [goal] draws a dashed goal mark across this bar's slot; [isEmpty] draws nothing. */
@Immutable
data class ChartBar(
    val value: Long,
    /** Shown above the bar; null = nothing. */
    val valueLabel: String?,
    /** Shown under the bar; null = nothing (labels may be wider than a bar). */
    val axisLabel: String?,
    /** Drawn in the full color; other bars are lighter. */
    val isHighlighted: Boolean = false,
    val goal: Int? = null,
    val isEmpty: Boolean = false,
)

/**
 * A simple bar chart drawn with Compose (no chart library). Bars grow from a baseline up to
 * [maxValue]. Screen readers get [description] instead of the individual bars. Its labels stop
 * growing at [DENSE_MAX_FONT_SCALE], so they fit under their bars with any text size.
 */
@Composable
fun BarChart(
    bars: List<ChartBar>,
    maxValue: Long,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    plotHeight: Dp = 120.dp,
) {
    CappedFontScale {
        BarChartContent(bars, maxValue, color, description, modifier, plotHeight)
    }
}

@Composable
private fun BarChartContent(
    bars: List<ChartBar>,
    maxValue: Long,
    color: Color,
    description: String,
    modifier: Modifier,
    plotHeight: Dp,
) {
    // Room for one line of label text (it grows with the text size, up to the cap).
    val labelHeight = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    val scheme = MaterialTheme.colorScheme
    val baseline = scheme.outlineVariant
    val goalColor = scheme.onSurfaceVariant
    val max = maxValue.coerceAtLeast(1)
    Column(modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(labelHeight + 2.dp + plotHeight)
                .drawBehind {
                    drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            bars.forEach { bar ->
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .drawBehind {
                            val goal = bar.goal ?: return@drawBehind
                            val plot = plotHeight.toPx()
                            val y = size.height - plot * (goal.toFloat() / max).coerceAtMost(1f)
                            drawLine(
                                color = goalColor,
                                start = Offset(-2.dp.toPx(), y),
                                end = Offset(size.width + 2.dp.toPx(), y),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                            )
                        },
                ) {
                    if (!bar.isEmpty) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            bar.valueLabel?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.wrapContentWidth(unbounded = true),
                                )
                            }
                            val fraction = (bar.value.toFloat() / max).coerceIn(0f, 1f)
                            // Zero still gets a thin stub, so an empty week reads as "0", not "no data".
                            val barHeight = maxOf(plotHeight * fraction, 3.dp)
                            Box(
                                Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(
                                        when {
                                            bar.value == 0L -> baseline
                                            bar.isHighlighted -> color
                                            else -> color.copy(alpha = 0.55f)
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(labelHeight + 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEach { bar ->
                Box(contentAlignment = Alignment.BottomCenter, modifier = Modifier.weight(1f)) {
                    bar.axisLabel?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (bar.isHighlighted) scheme.onSurface else scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.wrapContentWidth(unbounded = true),
                        )
                    }
                }
            }
        }
    }
}

/** Which bars get a date under them: every third one, counted back from the newest, so labels never overlap. */
fun showsAxisLabel(index: Int, lastIndex: Int): Boolean = (lastIndex - index) % 3 == 0
