package com.kharcha.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** Ring chart: one arc per category. */
@Composable
fun Donut(slices: List<Pair<Color, Double>>, centerTop: String, centerBottom: String, size: Dp = 190.dp) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 26.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val total = slices.sumOf { it.second }
            if (total <= 0.0) {
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                return@Canvas
            }
            val gap = if (slices.size > 1) 1.5f else 0f
            var start = -90f
            slices.forEach { (color, value) ->
                val sweep = (value / total * 360.0).toFloat()
                drawArc(color, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, topLeft, arcSize, style = Stroke(stroke))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerTop, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(centerBottom, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Simple vertical bar chart.
 * [labels] – text under each bar ("" to skip). [valueLabels] – optional text above each bar.
 */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    color: Color,
    highlight: Int? = null,
    valueLabels: List<String>? = null,
    height: Dp = 150.dp,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val track = MaterialTheme.colorScheme.surfaceVariant

    Canvas(Modifier.fillMaxWidth().height(height)) {
        val n = values.size
        if (n == 0) return@Canvas
        val labelH = 18.dp.toPx()
        val topPad = if (valueLabels != null) 18.dp.toPx() else 4.dp.toPx()
        val chartBottom = size.height - labelH
        val chartH = chartBottom - topPad
        val slot = size.width / n
        val barW = slot * 0.62f
        val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val radius = CornerRadius(min(barW / 2, 6.dp.toPx()))

        values.forEachIndexed { i, v ->
            val x = i * slot + (slot - barW) / 2
            val h = (v / max * chartH).toFloat()
            if (v > 0) {
                val c = if (highlight == null || highlight == i) color else color.copy(alpha = 0.45f)
                drawRoundRect(c, Offset(x, chartBottom - h), Size(barW, h), radius)
            } else {
                drawRect(track, Offset(x, chartBottom - 2.dp.toPx()), Size(barW, 2.dp.toPx()))
            }

            val label = labels.getOrNull(i).orEmpty()
            if (label.isNotEmpty()) {
                val m = measurer.measure(label, labelStyle)
                drawText(m, topLeft = Offset(i * slot + slot / 2 - m.size.width / 2, chartBottom + 3.dp.toPx()))
            }
            val vl = valueLabels?.getOrNull(i).orEmpty()
            if (vl.isNotEmpty() && v > 0) {
                val m = measurer.measure(vl, labelStyle)
                drawText(m, topLeft = Offset(i * slot + slot / 2 - m.size.width / 2, chartBottom - h - m.size.height - 2.dp.toPx()))
            }
        }
    }
}
