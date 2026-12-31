package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CommandConfirmationEntity
import com.example.data.local.CommandExecutionRecordEntity
import com.example.data.local.JobExecutionEntity
import com.example.data.local.JobStateTransitionEntity
import com.example.data.local.OperationalNotificationEntity
import com.example.data.local.OperationalScheduleEntity
import com.example.data.phase7.CommandRiskLevel
import com.example.data.phase7.JobStatus
import com.example.data.phase7.ScheduleTimeCalculator
import com.example.ui.components.OmegaCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OmegaCobalt
import com.example.ui.theme.OmegaCyan
import com.example.ui.theme.OmegaError
import com.example.ui.theme.OmegaNavyBackground
import com.example.ui.theme.OmegaSuccess
import com.example.ui.theme.OmegaSurface
import com.example.ui.theme.OmegaSurfaceElevated
import com.example.ui.theme.OmegaSurfaceOutline
import com.example.ui.theme.OmegaTextMuted
import com.example.ui.theme.OmegaTextSecondary
import com.example.ui.theme.OmegaWarning

fun executionStatusColor(status: String): Color = when (status.uppercase()) {
    "EXECUTED", "COMPLETED" -> OmegaSuccess
    "RUNNING", "VALIDATING", "QUEUED" -> OmegaCyan
    "CONFIRMATION_REQUIRED", "UNSUPPORTED", "CANCEL_REQUESTED", "PAUSED" -> OmegaWarning
    "DENIED", "FAILED", "INVALID", "EXPIRED", "CANCELLED" -> OmegaError
    else -> OmegaTextSecondary
}

fun riskLevelColor(risk: String): Color = when (CommandRiskLevel.fromRaw(risk)) {
    CommandRiskLevel.READ_ONLY -> OmegaCyan
    CommandRiskLevel.STANDARD_EXECUTION -> OmegaCobalt
    CommandRiskLevel.PRIVILEGED_EXECUTION -> OmegaWarning
    CommandRiskLevel.DESTRUCTIVE_OR_IRREVERSIBLE -> OmegaError
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandExecutionRecordCard(
    record: CommandExecutionRecordEntity,
    isHighlighted: Boolean = false,
    canRerun: Boolean = true,
    onRerun: ((String) -> Unit)? = null,
    onCancelJob: ((String) -> Unit)? = null,
    onRetryJob: ((String) -> Unit)? = null
) {
    val statusColor = executionStatusColor(record.executionStatus)
    val riskColor = riskLevelColor(record.riskLevel)

    OmegaCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (isHighlighted) OmegaSurfaceElevated else OmegaSurface,
        borderColor = if (isHighlighted) statusColor.copy(alpha = 0.6f) else OmegaSurfaceOutline
    ) {
        if (isHighlighted) {
            Text(
                text = "LATEST EXECUTION RESULT",
                style = MaterialTheme.typography.labelMedium,
                color = OmegaCyan
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StatusBadge(text = record.executionStatus, color = statusColor)
            StatusBadge(text = CommandRiskLevel.fromRaw(record.riskLevel).label, color = riskColor)
            Text(
                text = "${record.durationMs}ms",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Text(
                text = formatTimestamp(record.createdAtMs),
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "> ${record.originalCommand}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))

        Surface(
            color = OmegaNavyBackground,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, OmegaSurfaceOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Operation: ${record.operationType} | Actor: ${record.responsibleRole}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaCobalt
                )
                Text(
                    text = "Scope: ${record.targetPlatform} / ${record.targetCategory} / ${record.targetTimeframe}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextSecondary
                )
                Text(
                    text = "Provenance: ${record.sourceReferences} | Audit: ${record.auditRef}" +
                        (record.jobId?.let { " | Job: $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )
                if (!record.datasetFingerprint.isNullOrBlank()) {
                    Text(
                        text = "SHA-256: ${record.datasetFingerprint.take(24)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = OmegaTextMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = record.resultSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!record.errorDetails.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Error: ${record.errorDetails}",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaError
            )
        }
        if (record.limitations.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Limitations: ${record.limitations}",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaWarning
            )
        }

        if ((canRerun && onRerun != null) || (record.jobId != null && (onCancelJob != null || onRetryJob != null))) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canRerun && onRerun != null &&
                    record.executionStatus !in setOf("CONFIRMATION_REQUIRED") &&
                    record.operationType !in setOf("EMPTY_INPUT", "OVERSIZED_INPUT", "INJECTION_BLOCKED", "PRIVILEGE_ESCALATION_BLOCKED", "CLEAR_COMMAND_HISTORY", "DELETE_SCHEDULE")
                ) {
                    OutlinedButton(
                        onClick = { onRerun(record.originalCommand) },
                        border = BorderStroke(1.dp, OmegaCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Replay, contentDescription = "Re-run command", modifier = Modifier.size(16.dp), tint = OmegaCyan)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Re-run", color = OmegaCyan)
                    }
                }
                if (record.jobId != null && record.executionStatus == "FAILED" && onRetryJob != null) {
                    OutlinedButton(
                        onClick = { onRetryJob(record.jobId) },
                        border = BorderStroke(1.dp, OmegaWarning.copy(alpha = 0.6f)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Retry job", modifier = Modifier.size(16.dp), tint = OmegaWarning)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry Job", color = OmegaWarning)
                    }
                }
                if (record.jobId != null && record.executionStatus in setOf("QUEUED", "RUNNING", "VALIDATING") && onCancelJob != null) {
                    OutlinedButton(
                        onClick = { onCancelJob(record.jobId) },
                        border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.6f)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Cancel, contentDescription = "Cancel job", modifier = Modifier.size(16.dp), tint = OmegaError)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel", color = OmegaError)
                    }
                }
            }
        }
    }
}

@Composable
fun PendingConfirmationCard(
    confirmation: CommandConfirmationEntity,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit
) {
    OmegaCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_confirmation_card_${confirmation.confirmationId}"),
        containerColor = OmegaSurfaceElevated,
        borderColor = OmegaError.copy(alpha = 0.65f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Shield, contentDescription = null, tint = OmegaError)
            Text(
                text = "EXPLICIT CONFIRMATION REQUIRED",
                style = MaterialTheme.typography.labelMedium,
                color = OmegaError,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = confirmation.originalCommand,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = confirmation.impactSummary,
            style = MaterialTheme.typography.bodySmall,
            color = OmegaWarning
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Risk: ${confirmation.riskLevel} | Expires: ${formatTimestamp(confirmation.expiresAtMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { onApprove(confirmation.confirmationId) },
                colors = ButtonDefaults.buttonColors(containerColor = OmegaError, contentColor = Color.White),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_approve_button")
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Approve & Execute")
            }
            OutlinedButton(
                onClick = { onReject(confirmation.confirmationId) },
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_reject_button")
            ) {
                Text("Reject")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobExecutionCard(
    job: JobExecutionEntity,
    canOperate: Boolean,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onInspectTransitions: (JobExecutionEntity) -> Unit
) {
    val status = JobStatus.fromRaw(job.currentStatus)
    val badgeColor = executionStatusColor(job.currentStatus)
    val durationMs = ((job.completedAtMs ?: System.currentTimeMillis()) - (job.startedAtMs ?: job.createdAtMs)).coerceAtLeast(0L)

    OmegaCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (status.isActive) OmegaCyan.copy(alpha = 0.6f) else OmegaSurfaceOutline
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(text = status.label, color = badgeColor)
            Text(
                text = "${job.jobId} · ${durationMs}ms",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = job.operationType.replace('_', ' '),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = job.originalCommand,
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (job.progressPercent.coerceIn(0, 100) / 100f) },
            modifier = Modifier.fillMaxWidth(),
            color = badgeColor,
            trackColor = OmegaNavyBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${job.progressLabel} (${job.progressPercent}%) · Retries: ${job.retryCount}/${job.maxRetries} · Role: ${job.responsibleRole}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
        if (!job.resultSummary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = job.resultSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (!job.errorDetails.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Error: ${job.errorDetails}",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaError
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { onInspectTransitions(job) },
                border = BorderStroke(1.dp, OmegaSurfaceOutline),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Timeline")
            }
            if (canOperate && status.isCancellable()) {
                OutlinedButton(
                    onClick = { onCancel(job.jobId) },
                    border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.6f)),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaError)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cancel", color = OmegaError)
                }
            }
            if (canOperate && status.isRetryable()) {
                OutlinedButton(
                    onClick = { onRetry(job.jobId) },
                    border = BorderStroke(1.dp, OmegaWarning.copy(alpha = 0.6f)),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaWarning)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retry", color = OmegaWarning)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OperationalScheduleCard(
    schedule: OperationalScheduleEntity,
    canManage: Boolean,
    canRunNow: Boolean,
    platformStatusLabel: String?,
    onToggleEnabled: (String, Boolean) -> Unit,
    onRunNow: (String) -> Unit,
    onEdit: (OperationalScheduleEntity) -> Unit,
    onDeleteRequest: (OperationalScheduleEntity) -> Unit
) {
    OmegaCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = schedule.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${schedule.operationType.replace('_', ' ')} · every ${schedule.frequencyMinutes}m (${schedule.timezoneId})",
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaCobalt
                )
            }
            Switch(
                checked = schedule.isEnabled,
                enabled = canManage,
                onCheckedChange = { onToggleEnabled(schedule.scheduleId, it) }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Scope: ${schedule.targetPlatform} / ${schedule.targetCategory} | Retries: ${schedule.retryLimit} | Failures: ${schedule.failureCount}",
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Text(
            text = "Next: ${ScheduleTimeCalculator.formatInTimezone(schedule.nextExecutionAtMs, schedule.timezoneId)} | Last: ${ScheduleTimeCalculator.formatInTimezone(schedule.lastExecutionAtMs, schedule.timezoneId)} (${schedule.lastExecutionStatus ?: "NONE"})",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
        if (platformStatusLabel == "NOT_CONFIGURED") {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Honest state: Target platform is NOT_CONFIGURED — checks will report NOT_CONFIGURED until configured.",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaWarning
            )
        }
        if (!schedule.lastError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Last Error: ${schedule.lastError}",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaError
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (canRunNow) {
                OutlinedButton(
                    onClick = { onRunNow(schedule.scheduleId) },
                    border = BorderStroke(1.dp, OmegaCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaCyan)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Run Now", color = OmegaCyan)
                }
            }
            if (canManage) {
                OutlinedButton(
                    onClick = { onEdit(schedule) },
                    border = BorderStroke(1.dp, OmegaSurfaceOutline),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit")
                }
                OutlinedButton(
                    onClick = { onDeleteRequest(schedule) },
                    border = BorderStroke(1.dp, OmegaError.copy(alpha = 0.55f)),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = OmegaError)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = OmegaError)
                }
            }
        }
    }
}

@Composable
fun OperationalNotificationCard(
    notification: OperationalNotificationEntity,
    onMarkRead: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val color = when (notification.severity.uppercase()) {
        "ERROR" -> OmegaError
        "WARNING" -> OmegaWarning
        "SUCCESS" -> OmegaSuccess
        else -> OmegaCyan
    }
    OmegaCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (!notification.isRead) OmegaSurfaceElevated else OmegaSurface,
        borderColor = if (!notification.isRead) color.copy(alpha = 0.5f) else OmegaSurfaceOutline
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(
                    text = notification.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (notification.occurrenceCount > 1) {
                StatusBadge(text = "x${notification.occurrenceCount}", color = color)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = notification.message,
            style = MaterialTheme.typography.bodySmall,
            color = OmegaTextSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${notification.eventType} · Last: ${formatTimestamp(notification.lastOccurredAtMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = OmegaTextMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!notification.isRead) {
                TextButton(onClick = { onMarkRead(notification.notificationId) }, modifier = Modifier.height(48.dp)) {
                    Text("Mark Read", color = OmegaCyan)
                }
            }
            TextButton(onClick = { onDismiss(notification.notificationId) }, modifier = Modifier.height(48.dp)) {
                Text("Dismiss", color = OmegaTextSecondary)
            }
        }
    }
}

@Composable
fun TransitionRow(transition: JobStateTransitionEntity) {
    val color = executionStatusColor(transition.toState)
    Surface(
        color = OmegaNavyBackground,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, OmegaSurfaceOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${transition.fromState ?: "NEW"} → ${transition.toState}",
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = formatTimestamp(transition.transitionedAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = OmegaTextMuted
                )
            }
            Text(
                text = "Job ${transition.jobId} · ${transition.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = OmegaTextSecondary
            )
            Text(
                text = "Actor: ${transition.actorRole}",
                style = MaterialTheme.typography.labelSmall,
                color = OmegaTextMuted
            )
        }
    }
}
