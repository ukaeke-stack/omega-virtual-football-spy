package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.PlatformEntity
import com.example.data.model.ActivitySeverity
import com.example.data.model.PlatformConnectionStatus
import com.example.ui.state.DashboardMetrics
import com.example.ui.theme.OmegaCobalt
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurface
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OmegaLogo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerR = minOf(w, h) * 0.45f
        val ringStroke = maxOf(1.5f, w * 0.055f)
        val omegaStroke = maxOf(2f, w * 0.095f)

        // Outer cobalt radar ring
        drawCircle(
            color = OmegaCobalt,
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = ringStroke)
        )

        // Cardinal reticle ticks
        val tickLen = outerR * 0.22f
        drawLine(OmegaCyan, Offset(cx, cy - outerR - tickLen * 0.35f), Offset(cx, cy - outerR + tickLen), ringStroke)
        drawLine(OmegaCyan, Offset(cx, cy + outerR - tickLen), Offset(cx, cy + outerR + tickLen * 0.35f), ringStroke)
        drawLine(OmegaCyan, Offset(cx - outerR - tickLen * 0.35f, cy), Offset(cx - outerR + tickLen, cy), ringStroke)
        drawLine(OmegaCyan, Offset(cx + outerR - tickLen, cy), Offset(cx + outerR + tickLen * 0.35f, cy), ringStroke)

        // Inner Omega arc
        val arcR = outerR * 0.56f
        drawArc(
            color = OmegaCyan,
            startAngle = 140f,
            sweepAngle = 260f,
            useCenter = false,
            topLeft = Offset(cx - arcR, cy - arcR - outerR * 0.06f),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(width = omegaStroke, cap = StrokeCap.Round)
        )

        // Omega feet
        val footY = cy + arcR * 0.68f
        val footInner = arcR * 0.58f
        val footOuter = arcR * 1.05f
        drawLine(OmegaCyan, Offset(cx - footOuter, footY), Offset(cx - footInner, footY), omegaStroke, StrokeCap.Round)
        drawLine(OmegaCyan, Offset(cx + footInner, footY), Offset(cx + footOuter, footY), omegaStroke, StrokeCap.Round)
    }
}

@Composable
fun OmegaCard(
    modifier: Modifier = Modifier,
    containerColor: Color = OmegaSurface,
    borderColor: Color = OmegaSurfaceOutline,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun connectionStatusColor(status: PlatformConnectionStatus): Color = when (status) {
    PlatformConnectionStatus.DATA_VERIFIED -> OmegaSuccess
    PlatformConnectionStatus.HTTP_REACHABLE -> OmegaCyan
    PlatformConnectionStatus.CONNECTING -> OmegaCobalt
    PlatformConnectionStatus.NOT_CONFIGURED,
    PlatformConnectionStatus.TEMPORARILY_UNAVAILABLE -> OmegaWarning
    PlatformConnectionStatus.AUTHENTICATION_REQUIRED,
    PlatformConnectionStatus.ACCESS_RESTRICTED,
    PlatformConnectionStatus.DISCONNECTED,
    PlatformConnectionStatus.ERROR -> OmegaError
}

fun severityColor(severity: ActivitySeverity): Color = when (severity) {
    ActivitySeverity.SUCCESS -> OmegaSuccess
    ActivitySeverity.INFO -> OmegaCyan
    ActivitySeverity.WARNING -> OmegaWarning
    ActivitySeverity.ERROR -> OmegaError
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = OmegaTextSecondary
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun PlannedPhaseBanner(
    phaseLabel: String,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    OmegaCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = OmegaSurfaceElevated,
        borderColor = OmegaWarning.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = "Planned phase indicator",
                tint = OmegaWarning,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusBadge(text = phaseLabel, color = OmegaWarning)
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OmegaTextSecondary
                )
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector = Icons.Outlined.Info,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    OmegaCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = OmegaSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(OmegaCyan.copy(alpha = 0.1f))
                    .border(1.dp, OmegaCyan.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = OmegaCyan,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = OmegaTextSecondary
            )
        }
    }
}

@Composable
fun DayZeroDataCharts(
    metrics: DashboardMetrics,
    platforms: List<PlatformEntity>,
    modifier: Modifier = Modifier
) {
    OmegaCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Data Growth & Quality Telemetry",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Driven strictly by verified Day Zero database records (no fabricated baselines).",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Records by Platform horizontal bar chart
        Text(
            text = "RECORDS BY PLATFORM",
            style = MaterialTheme.typography.labelMedium,
            color = OmegaCyan
        )
        Spacer(modifier = Modifier.height(8.dp))
        val maxEvents = maxOf(1, platforms.maxOfOrNull { it.eventsObservedCount } ?: 0)
        platforms.forEach { platform ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = platform.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(84.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                ) {
                    drawRoundRect(
                        color = OmegaSurfaceOutline,
                        size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                    )
                    val fraction = platform.eventsObservedCount.toFloat() / maxEvents.toFloat()
                    if (fraction > 0f) {
                        drawRoundRect(
                            color = OmegaCyan,
                            size = Size(size.width * fraction, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "${platform.eventsObservedCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = OmegaTextSecondary,
                    modifier = Modifier.width(34.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "RECORDS BY VIRTUAL FOOTBALL CATEGORY (SEPARATED)",
            style = MaterialTheme.typography.labelMedium,
            color = OmegaCyan
        )
        Spacer(modifier = Modifier.height(8.dp))
        val categoryBars = listOf(
            "Scheduled Virtual" to metrics.scheduledCount,
            "Instant Virtual" to metrics.instantCount,
            "eFootball" to metrics.efootballCount
        )
        val maxCat = maxOf(1, categoryBars.maxOf { it.second })
        categoryBars.forEach { (label, count) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(120.dp)
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                ) {
                    drawRoundRect(
                        color = OmegaSurfaceOutline,
                        size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                    )
                    val fraction = count.toFloat() / maxCat.toFloat()
                    if (fraction > 0f) {
                        drawRoundRect(
                            color = OmegaCobalt,
                            size = Size(size.width * fraction, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelMedium,
                    color = OmegaTextSecondary,
                    modifier = Modifier.width(34.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Quality Score Avg: ${if (platforms.isEmpty()) 0 else platforms.sumOf { it.dataQualityScore } / platforms.size}%",
                style = MaterialTheme.typography.labelMedium,
                color = OmegaTextMuted
            )
            Text(
                text = "Day Zero Verified Baseline",
                style = MaterialTheme.typography.labelMedium,
                color = OmegaTextMuted
            )
        }
    }
}

fun formatTimestamp(ms: Long?): String {
    if (ms == null || ms <= 0L) return "Never"
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(ms))
}
