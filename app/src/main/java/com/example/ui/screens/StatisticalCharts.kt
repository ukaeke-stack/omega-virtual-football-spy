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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OmegaCobalt
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun DistributionBarChart(
    frequencyMapJson: String,
    barColor: Color = OmegaCyan,
    modifier: Modifier = Modifier
) {
    val entries = runCatching {
        val obj = JSONObject(frequencyMapJson)
        buildList {
            obj.keys().forEach { key ->
                val node = obj.optJSONObject(key)
                if (node != null) add(Triple(key, node.optInt("count", 0), node.optDouble("pct", 0.0)))
            }
        }.take(10)
    }.getOrDefault(emptyList())

    if (entries.isEmpty()) {
        Text("No frequency bars available.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
        return
    }
    val maxCount = entries.maxOf { it.second }.coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val slotW = size.width / entries.size
            val barW = (slotW * 0.62f).coerceAtLeast(6f)
            entries.forEachIndexed { idx, (_, count, _) ->
                val ratio = count.toFloat() / maxCount.toFloat()
                val h = (size.height - 12f) * ratio
                val x = idx * slotW + (slotW - barW) / 2f
                val y = size.height - h
                drawRoundRect(
                    color = barColor.copy(alpha = 0.85f),
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            entries.forEach { (label, cnt, pct) ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(label, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = OmegaTextSecondary)
                    Text("$cnt", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
                    Text("${String.format(Locale.US, "%.0f", pct)}%", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
                }
            }
        }
    }
}

@Composable
fun RollingAverageLineChart(
    rollingJson: String,
    modifier: Modifier = Modifier
) {
    val points = runCatching {
        val arr = JSONArray(rollingJson)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(o.optDouble("totalGoals", 0.0) to o.optDouble("rollingMean", 0.0))
            }
        }
    }.getOrDefault(emptyList())

    if (points.size < 2) {
        Text("Requires at least 2 chronological events for rolling curve.", style = MaterialTheme.typography.bodySmall, color = OmegaTextMuted)
        return
    }

    val maxY = points.maxOf { maxOf(it.first, it.second) }.coerceAtLeast(1.0)
    val minY = points.minOf { minOf(it.first, it.second) }.coerceAtMost(0.0)
    val span = (maxY - minY).coerceAtLeast(1.0)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val stepX = size.width / (points.size - 1).coerceAtLeast(1)
            // Grid lines
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = size.height * frac
                drawLine(
                    color = OmegaSurfaceOutline.copy(alpha = 0.5f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
            }
            // Actual total goals dots
            points.forEachIndexed { idx, (raw, _) ->
                val x = idx * stepX
                val y = size.height - (((raw - minY) / span).toFloat() * (size.height - 16f) + 8f)
                drawCircle(color = OmegaCobalt.copy(alpha = 0.65f), radius = 4f, center = Offset(x, y))
            }
            // Rolling average path
            val path = Path()
            points.forEachIndexed { idx, (_, avg) ->
                val x = idx * stepX
                val y = size.height - (((avg - minY) / span).toFloat() * (size.height - 16f) + 8f)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path = path, color = OmegaCyan, style = Stroke(width = 3.5f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Cyan line: Backward rolling mean · Dots: Match total goals", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text("n=${points.size}", style = MaterialTheme.typography.labelSmall, color = OmegaCyan)
        }
    }
}

@Composable
fun CredibleIntervalBar(
    observedFreq: Double,
    posteriorMean: Double,
    ciLow: Double,
    ciHigh: Double,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val midY = size.height / 2f
            drawLine(
                color = OmegaSurfaceOutline,
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 4f
            )
            val loX = (ciLow.coerceIn(0.0, 1.0) * size.width).toFloat()
            val hiX = (ciHigh.coerceIn(0.0, 1.0) * size.width).toFloat()
            drawRoundRect(
                color = OmegaCyan.copy(alpha = 0.45f),
                topLeft = Offset(loX, midY - 6f),
                size = Size((hiX - loX).coerceAtLeast(4f), 12f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            val postX = (posteriorMean.coerceIn(0.0, 1.0) * size.width).toFloat()
            drawCircle(color = OmegaCyan, radius = 6f, center = Offset(postX, midY))
            val obsX = (observedFreq.coerceIn(0.0, 1.0) * size.width).toFloat()
            drawLine(
                color = OmegaWarning,
                start = Offset(obsX, 2f),
                end = Offset(obsX, size.height - 2f),
                strokeWidth = 3f
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0%", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text("Bar: 95% CI · Dot: Posterior · Tick: Observed", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
            Text("100%", style = MaterialTheme.typography.labelSmall, color = OmegaTextMuted)
        }
    }
}

@Composable
fun TransitionMatrixGrid(
    stateLabelsJson: String,
    probabilityMatrixJson: String,
    countsMatrixJson: String
) {
    val parsed = runCatching {
        val arr = JSONArray(stateLabelsJson)
        val labels = List(arr.length()) { arr.getString(it) }
        val pObj = JSONObject(probabilityMatrixJson)
        val cObj = JSONObject(countsMatrixJson)
        Triple(labels, pObj, cObj)
    }.getOrNull() ?: return

    val (labels, pObj, cObj) = parsed
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.width(56.dp))
            labels.forEach { col ->
                Text(
                    text = col.take(5),
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaCyan,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        labels.forEach { row ->
            val pRow = pObj.optJSONObject(row)
            val cRow = cObj.optJSONObject(row)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.take(6),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = OmegaTextSecondary,
                    modifier = Modifier.width(56.dp)
                )
                labels.forEach { col ->
                    val prob = pRow?.optDouble(col, 0.0) ?: 0.0
                    val cnt = cRow?.optInt(col, 0) ?: 0
                    val bg = OmegaCyan.copy(alpha = (prob.toFloat() * 0.65f).coerceIn(0.04f, 0.72f))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(1.dp)
                            .background(bg, RoundedCornerShape(4.dp))
                            .border(0.5.dp, OmegaSurfaceOutline, RoundedCornerShape(4.dp))
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${(prob * 100).toInt()}%\n($cnt)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
