package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.GitHubJobDto
import com.example.domain.BuildTargetKind
import com.example.domain.CiBuildPhase
import com.example.domain.JobProgressInfo
import com.example.domain.RunProgressSummary
import com.example.ui.JobLogState
import com.example.ui.theme.CodeBlockBackground
import com.example.ui.theme.CodeBlockText
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CiSummaryMetricsStrip(
    totalRuns: Int,
    activeCount: Int,
    passedCount: Int,
    failedCount: Int,
    autoPolling: Boolean,
    lastSyncedAtMillis: Long?,
    modifier: Modifier = Modifier,
) {
    val pulseAlpha = if (activeCount > 0) {
        val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_alpha",
        )
        animated
    } else {
        1f
    }

    val syncTimeLabel = remember(lastSyncedAtMillis) {
        if (lastSyncedAtMillis == null) {
            "Not synced"
        } else {
            val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
            "Synced ${fmt.format(Date(lastSyncedAtMillis))}"
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (activeCount > 0) StatusRunning.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (activeCount > 0) StatusRunning.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(if (activeCount > 0) pulseAlpha else 1f)
                            .clip(CircleShape)
                            .background(if (activeCount > 0) StatusRunning else StatusSuccess),
                    )
                    Text(
                        text = when {
                            activeCount > 0 && autoPolling -> "LIVE MONITOR  |  12S POLL"
                            activeCount > 0 -> "ACTIVE BUILDS RUNNING"
                            else -> "GITHUB ACTIONS CONNECTED"
                        },
                        style = MonoBadgeStyle,
                        color = if (activeCount > 0) StatusRunning else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = syncTimeLabel,
                style = MonoBadgeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                label = "Runs",
                value = totalRuns.toString(),
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Active",
                value = activeCount.toString(),
                accent = StatusRunning,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Passed",
                value = passedCount.toString(),
                accent = StatusSuccess,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = "Failed",
                value = failedCount.toString(),
                accent = StatusError,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TrackedRunHeroCard(
    summary: RunProgressSummary,
    isLoadingJobs: Boolean,
    isLatestRun: Boolean,
    onJumpToLatest: () -> Unit,
    onOpenRunInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val phaseColor = phaseToColor(summary.overallPhase)
    val animatedProgress by animateFloatAsState(
        targetValue = summary.overallProgress,
        animationSpec = tween(400),
        label = "overall_progress",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tracked_run_hero_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, phaseColor.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (isLatestRun) "LATEST PIPELINE" else "PINNED RUN",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (!isLatestRun) {
                            TextButton(
                                onClick = onJumpToLatest,
                                modifier = Modifier.testTag("jump_latest_run_button"),
                            ) {
                                Text("Latest", style = MonoBadgeStyle)
                            }
                        }
                    }
                    Text(
                        text = summary.run.displayTitle ?: summary.run.name ?: "Build #${summary.run.runNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RunStatusPill(status = summary.run.status, conclusion = summary.run.conclusion)
            }

            val metaParts = buildList {
                add("#${summary.run.runNumber}")
                summary.run.headBranch?.let { add(it) }
                summary.run.headSha?.take(7)?.let { add(it) }
                summary.run.event?.let { add(it) }
                summary.durationLabel?.let { add(it) }
            }.joinToString("  |  ")

            Text(
                text = metaParts,
                style = MonoBadgeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            isLoadingJobs && summary.totalSteps == 0 -> "Fetching workflow job telemetry..."
                            summary.totalSteps > 0 -> "${summary.completedSteps} / ${summary.totalSteps} steps completed"
                            summary.overallPhase == CiBuildPhase.QUEUED -> "Waiting for GitHub Actions runner..."
                            else -> "Overall workflow progress"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${(animatedProgress * 100f).roundToInt()}%",
                        style = MonoBadgeStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = phaseColor,
                    )
                }

                if (summary.overallPhase == CiBuildPhase.QUEUED || (isLoadingJobs && summary.totalSteps == 0)) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .testTag("overall_progress_bar"),
                        color = phaseColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .testTag("overall_progress_bar"),
                        color = phaseColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(
                    onClick = onOpenRunInBrowser,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hero_open_run_browser"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(id = R.string.cd_open_browser),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View on GitHub")
                }
            }
        }
    }
}

@Composable
fun ApkIpaBuildMatrix(
    summary: RunProgressSummary,
    isLoadingJobs: Boolean,
    activeLogJobId: Long?,
    onInspectJobLogs: (Long) -> Unit,
    onOpenPackages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val sideBySide = maxWidth >= 560.dp
        if (sideBySide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BuildTargetCard(
                    target = BuildTargetKind.APK,
                    jobInfo = summary.apkJob,
                    isLoadingJobs = isLoadingJobs,
                    isLogSelected = summary.apkJob?.job?.id == activeLogJobId,
                    onInspectLogs = { summary.apkJob?.let { onInspectJobLogs(it.job.id) } },
                    onOpenPackages = onOpenPackages,
                    modifier = Modifier.weight(1f),
                )
                BuildTargetCard(
                    target = BuildTargetKind.IPA,
                    jobInfo = summary.ipaJob,
                    isLoadingJobs = isLoadingJobs,
                    isLogSelected = summary.ipaJob?.job?.id == activeLogJobId,
                    onInspectLogs = { summary.ipaJob?.let { onInspectJobLogs(it.job.id) } },
                    onOpenPackages = onOpenPackages,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BuildTargetCard(
                    target = BuildTargetKind.APK,
                    jobInfo = summary.apkJob,
                    isLoadingJobs = isLoadingJobs,
                    isLogSelected = summary.apkJob?.job?.id == activeLogJobId,
                    onInspectLogs = { summary.apkJob?.let { onInspectJobLogs(it.job.id) } },
                    onOpenPackages = onOpenPackages,
                )
                BuildTargetCard(
                    target = BuildTargetKind.IPA,
                    jobInfo = summary.ipaJob,
                    isLoadingJobs = isLoadingJobs,
                    isLogSelected = summary.ipaJob?.job?.id == activeLogJobId,
                    onInspectLogs = { summary.ipaJob?.let { onInspectJobLogs(it.job.id) } },
                    onOpenPackages = onOpenPackages,
                )
            }
        }
    }
}

@Composable
private fun BuildTargetCard(
    target: BuildTargetKind,
    jobInfo: JobProgressInfo?,
    isLoadingJobs: Boolean,
    isLogSelected: Boolean,
    onInspectLogs: () -> Unit,
    onOpenPackages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isApk = target == BuildTargetKind.APK
    val title = if (isApk) "Android APK" else "iOS IPA"
    val targetTag = if (isApk) "apk_build_card" else "ipa_build_card"
    val brandAccent = if (isApk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
    val phase = jobInfo?.phase ?: CiBuildPhase.IDLE
    val phaseColor = if (jobInfo == null) MaterialTheme.colorScheme.onSurfaceVariant else phaseToColor(phase)

    val animatedProgress by animateFloatAsState(
        targetValue = jobInfo?.progress ?: 0f,
        animationSpec = tween(350),
        label = "${target.name}_progress",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(targetTag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isLogSelected || phase == CiBuildPhase.FAILED) 1.5.dp else 1.dp,
            color = when {
                phase == CiBuildPhase.FAILED -> StatusError.copy(alpha = 0.65f)
                isLogSelected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = brandAccent.copy(alpha = 0.16f),
                    ) {
                        Icon(
                            imageVector = if (isApk) Icons.Rounded.Android else Icons.Rounded.PhoneIphone,
                            contentDescription = title,
                            tint = brandAccent,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = jobInfo?.job?.runnerName
                                ?: if (isApk) "ubuntu-latest" else "macos-latest",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (jobInfo != null) {
                    RunStatusPill(status = jobInfo.job.status, conclusion = jobInfo.job.conclusion)
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = if (isLoadingJobs) "LOADING" else "NOT IN RUN",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (jobInfo == null) {
                Text(
                    text = if (isLoadingJobs) {
                        "Checking workflow run for $title job..."
                    } else {
                        "No $title build job detected in this workflow run."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = jobInfo.activeStepName ?: jobInfo.job.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (phase == CiBuildPhase.FAILED) StatusError else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val stepText = if (jobInfo.totalSteps > 0) {
                            "${jobInfo.completedSteps}/${jobInfo.totalSteps}  |  ${(animatedProgress * 100f).roundToInt()}%"
                        } else {
                            "${(animatedProgress * 100f).roundToInt()}%"
                        }
                        Text(
                            text = stepText,
                            style = MonoBadgeStyle,
                            color = phaseColor,
                        )
                    }

                    if (phase == CiBuildPhase.QUEUED) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .testTag("${target.name.lowercase()}_progress_bar"),
                            color = phaseColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .testTag("${target.name.lowercase()}_progress_bar"),
                            color = phaseColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            drawStopIndicator = {},
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = jobInfo.durationLabel?.let { "Duration: $it" } ?: jobInfo.job.name,
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (phase == CiBuildPhase.SUCCESS) {
                            OutlinedButton(
                                onClick = onOpenPackages,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("${target.name.lowercase()}_packages_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Inventory2,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Packages")
                            }
                        }
                        OutlinedButton(
                            onClick = onInspectLogs,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("${target.name.lowercase()}_logs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = if (phase == CiBuildPhase.FAILED) StatusError else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (phase == CiBuildPhase.FAILED) "Error Log" else "Logs")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuildErrorLogTerminal(
    jobs: List<GitHubJobDto>,
    activeJobId: Long?,
    jobLogsByJobId: Map<Long, JobLogState>,
    onSelectJob: (Long) -> Unit,
    onRefreshLogs: (Long) -> Unit,
    onCopyLogs: (String) -> Unit,
    onOpenJobInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (jobs.isEmpty()) return
    val focusedJob = jobs.firstOrNull { it.id == activeJobId }
        ?: jobs.firstOrNull { it.conclusion.equals("failure", ignoreCase = true) }
        ?: jobs.first()

    val logState = jobLogsByJobId[focusedJob.id] ?: JobLogState.Idle
    var showErrorsOnly by remember(focusedJob.id) {
        mutableStateOf(focusedJob.conclusion.equals("failure", ignoreCase = true))
    }

    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("build_error_log_terminal"),
        shape = MaterialTheme.shapes.large,
        color = CodeBlockBackground,
        border = BorderStroke(
            1.dp,
            if (focusedJob.conclusion.equals("failure", ignoreCase = true)) {
                StatusError.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = if (focusedJob.conclusion.equals("failure", ignoreCase = true)) {
                            StatusError
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = "BUILD LOG INSPECTOR",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = focusedJob.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = CodeBlockText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (logState is JobLogState.Success) {
                        val copyPayload = remember(logState, showErrorsOnly) {
                            val lines = if (showErrorsOnly && logState.logs.errorLines.isNotEmpty()) {
                                logState.logs.errorLines
                            } else {
                                logState.logs.tailLines
                            }
                            lines.joinToString("\n")
                        }
                        IconButton(
                            onClick = { onCopyLogs(copyPayload) },
                            modifier = Modifier.testTag("copy_job_logs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy job logs",
                                tint = CodeBlockText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { onRefreshLogs(focusedJob.id) },
                        modifier = Modifier.testTag("refresh_job_logs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(id = R.string.cd_refresh),
                            tint = CodeBlockText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    focusedJob.htmlUrl?.let { url ->
                        IconButton(
                            onClick = { onOpenJobInBrowser(url) },
                            modifier = Modifier.testTag("open_job_browser_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(id = R.string.cd_open_browser),
                                tint = CodeBlockText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (jobs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    jobs.forEach { job ->
                        val isFail = job.conclusion.equals("failure", ignoreCase = true)
                        FilterChip(
                            selected = job.id == focusedJob.id,
                            onClick = { onSelectJob(job.id) },
                            label = {
                                Text(
                                    text = if (isFail) "${job.name} (Failed)" else job.name,
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.testTag("log_job_chip_${job.id}"),
                        )
                    }
                }
            }

            when (logState) {
                is JobLogState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Tap Load Logs to stream step output and error traces from GitHub Actions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { onRefreshLogs(focusedJob.id) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("load_job_logs_button"),
                        ) {
                            Text("Load Logs")
                        }
                    }
                }

                is JobLogState.Loading -> {
                    Row(
                        modifier = Modifier.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = StatusRunning,
                        )
                        Text(
                            text = "Streaming log archive from GitHub Actions...",
                            style = MonoCodeStyle,
                            color = CodeBlockText,
                        )
                    }
                }

                is JobLogState.Error -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = logState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusWarning,
                        )
                        val failedSteps = focusedJob.steps.filter {
                            it.conclusion.equals("failure", ignoreCase = true)
                        }
                        if (failedSteps.isNotEmpty()) {
                            Text(
                                text = "Failed steps detected: " + failedSteps.joinToString(", ") { "${it.number}. ${it.name}" },
                                style = MonoCodeStyle,
                                color = StatusError,
                            )
                        }
                    }
                }

                is JobLogState.Success -> {
                    val parsed = logState.logs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = showErrorsOnly,
                            onClick = { showErrorsOnly = true },
                            label = { Text("Errors (${parsed.errorLines.size})") },
                            modifier = Modifier.testTag("log_filter_errors"),
                        )
                        FilterChip(
                            selected = !showErrorsOnly,
                            onClick = { showErrorsOnly = false },
                            label = { Text("Tail (${parsed.tailLines.size})") },
                            modifier = Modifier.testTag("log_filter_tail"),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "${parsed.totalLineCount} lines",
                            style = MonoBadgeStyle,
                            color = Color(0xFF94A3B8),
                        )
                    }

                    val displayLines = if (showErrorsOnly) {
                        parsed.errorLines.ifEmpty {
                            listOf("No explicit error tokens found in log output. Switch to Tail to inspect the final lines.")
                        }
                    } else {
                        parsed.tailLines.ifEmpty { listOf("Log stream is empty.") }
                    }

                    val errorSet = remember(parsed.errorLines) { parsed.errorLines.toSet() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 280.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF05080E))
                            .padding(10.dp)
                            .verticalScroll(verticalScroll)
                            .horizontalScroll(horizontalScroll),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            displayLines.forEach { line ->
                                val isErrorLine = showErrorsOnly && parsed.errorLines.isNotEmpty() ||
                                    (line in errorSet && (
                                        line.contains("error", ignoreCase = true) ||
                                            line.contains("failure", ignoreCase = true) ||
                                            line.contains("exception", ignoreCase = true)
                                        ))
                                Text(
                                    text = line,
                                    style = MonoCodeStyle,
                                    color = if (isErrorLine) Color(0xFFFCA5A5) else CodeBlockText,
                                    modifier = if (isErrorLine) {
                                        Modifier
                                            .background(StatusError.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun phaseToColor(phase: CiBuildPhase): Color {
    return when (phase) {
        CiBuildPhase.QUEUED -> StatusWarning
        CiBuildPhase.RUNNING -> StatusRunning
        CiBuildPhase.SUCCESS -> StatusSuccess
        CiBuildPhase.FAILED -> StatusError
        CiBuildPhase.CANCELLED -> StatusWarning
        CiBuildPhase.SKIPPED, CiBuildPhase.IDLE -> Color(0xFF94A3B8)
    }
}
