package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.phase9.ChartSeriesData
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import java.util.Locale

@Composable
internal fun OmegaChartCard(
    chart: ChartSeriesData,
    accentColor: Color = OmegaCyan,
    modifier: Modifier = Modifier
) {
    OmegaCard(modifier = modifier.fillMaxWidth().testTag("rpt_chart_${chart.id}")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    chart.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge("n=${chart.sampleSize}", accentColor)
            }

            val hasData = if (chart.chartType == "MATRIX") {
                chart.matrixLabels.isNotEmpty() && chart.matrixValues.isNotEmpty()
            } else {
                chart.points.isNotEmpty()
            }

            if (!hasData) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .border(1.dp, OmegaSurfaceOutline, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "NO_DATA — No eligible records available for this chart yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OmegaTextMuted
                    )
                }
            } else {
                when (chart.chartType) {
                    "BAR" -> BarChartRows(chart, accentColor)
                    "LINE" -> LineChartCanvas(chart, accentColor)
                    "CREDIBLE_INTERVAL" -> CredibleIntervalPlot(chart, accentColor)
                    "MATRIX" -> TransitionHeatmap(chart)
                    else -> BarChartRows(chart, accentColor)
                }
            }

            Text(chart.legend, style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary)
            Text(chart.disclaimer, style = MaterialTheme.typography.labelSmall, color = OmegaWarning.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun BarChartRows(chart: ChartSeriesData, accentColor: Color) {
    val maxVal = chart.points.maxOfOrNull { it.value }?.coerceAtLeast(1.0) ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chart.points.take(10).forEach { pt ->
            val ratio = (pt.value / maxVal).toFloat().coerceIn(0f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(96.dp)
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                ) {
                    drawRect(
                        color = Color(0xFF12283C),
                        topLeft = Offset.Zero,
                        size = size
                    )
                    drawRect(
                        color = accentColor,
                        topLeft = Offset.Zero,
                        size = Size(size.width * ratio, size.height)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val formatted = if (pt.value % 1.0 == 0.0) pt.value.toInt().toString() else "%.2f".format(Locale.US, pt.value)
                Text(
                    "$formatted",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(44.dp)
                )
            }
        }
    }
}

@Composable
private fun LineChartCanvas(chart: ChartSeriesData, accentColor: Color) {
    val pts = chart.points.take(16)
    val minVal = pts.minOf { it.value }
    val maxVal = pts.maxOf { it.value }.coerceAtLeast(minVal + 0.5)
    val span = (maxVal - minVal).coerceAtLeast(0.1)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(Color(0xFF0A1926), RoundedCornerShape(8.dp))
        ) {
            val padX = 16f
            val padY = 18f
            val w = size.width - padX * 2
            val h = size.height - padY * 2
            val stepX = if (pts.size > 1) w / (pts.size - 1) else 0f

            val path = Path()
            pts.forEachIndexed { idx, p ->
                val x = padX + idx * stepX
                val y = padY + h - (((p.value - minVal) / span).toFloat() * h)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                drawCircle(color = accentColor, radius = 4.5f, center = Offset(x, y))
            }
            if (pts.size > 1) {
                drawPath(path = path, color = accentColor, style = Stroke(width = 3f))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Min: ${"%.2f".format(Locale.US, minVal)} ${chart.unitLabel}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text("Max: ${"%.2f".format(Locale.US, maxVal)} ${chart.unitLabel}", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        }
    }
}

@Composable
private fun CredibleIntervalPlot(chart: ChartSeriesData, accentColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chart.points.take(6).forEach { pt ->
            val low = (pt.lowBound ?: pt.value).toFloat().coerceIn(0f, 1f)
            val high = (pt.highBound ?: pt.value).toFloat().coerceIn(0f, 1f)
            val mean = pt.value.toFloat().coerceIn(0f, 1f)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(pt.label, style = MaterialTheme.typography.labelSmall, color = OmegaTextSecondary, maxLines = 1, modifier = Modifier.width(88.dp))
                Canvas(modifier = Modifier.weight(1f).height(18.dp)) {
                    val cy = size.height / 2f
                    drawLine(Color(0xFF1E3A54), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 3f)
                    drawLine(accentColor.copy(alpha = 0.7f), Offset(low * size.width, cy), Offset(high * size.width, cy), strokeWidth = 6f)
                    drawCircle(accentColor, radius = 6f, center = Offset(mean * size.width, cy))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "${"%.2f".format(Locale.US, mean)}",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.width(38.dp)
                )
            }
        }
    }
}

@Composable
private fun TransitionHeatmap(chart: ChartSeriesData) {
    val labels = chart.matrixLabels
    val matrix = chart.matrixValues
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.width(56.dp))
            labels.forEach { lbl ->
                Text(
                    lbl.take(5),
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        matrix.forEachIndexed { r, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    labels.getOrNull(r)?.take(6) ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextSecondary,
                    modifier = Modifier.width(56.dp)
                )
                row.forEach { prob ->
                    val alpha = prob.toFloat().coerceIn(0.08f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .background(OmegaCyan.copy(alpha = alpha * 0.7f), RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "%.0f%%".format(Locale.US, prob * 100.0),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
