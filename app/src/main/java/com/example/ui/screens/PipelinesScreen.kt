package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.GitHubJobDto
import com.example.data.remote.GitHubWorkflowDto
import com.example.data.remote.GitHubWorkflowRunDto
import com.example.domain.CiBuildPhase
import com.example.domain.CiStatusAnalyzer
import com.example.ui.RepoForgeUiState
import com.example.ui.RepoInspectState
import com.example.ui.components.AndroidKeystoreDialog
import com.example.ui.components.ApkIpaBuildMatrix
import com.example.ui.components.AppleCertificateDialog
import com.example.ui.components.BuildErrorLogTerminal
import com.example.ui.components.CiSummaryMetricsStrip
import com.example.ui.components.EmptySectionCard
import com.example.ui.components.RunStatusPill
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TrackedRunHeroCard
import com.example.ui.components.phaseToColor
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlin.math.roundToInt

private enum class RunHistoryFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    FAILED("Failed"),
    PASSED("Passed"),
}

@Composable
fun PipelinesScreen(
    uiState: RepoForgeUiState,
    onRefresh: () -> Unit,
    onTriggerWorkflow: (Long, String) -> Unit,
    onSelectTrackedRun: (Long) -> Unit,
    onLoadRunJobs: (Long) -> Unit,
    onLoadJobLogs: (Long, Boolean) -> Unit,
    onCopyLogs: (String) -> Unit,
    onCancelRun: (Long) -> Unit,
    onOpenUrl: (String) -> Unit,
    onGoToStudio: () -> Unit,
    onGoToWorkflowBuilder: () -> Unit,
    onOpenPackages: () -> Unit,
    onUploadAppleCertificateSecrets: (String, String, String, () -> Unit) -> Unit,
    onClearAppleCertError: () -> Unit,
    onSwitchToUnsignedIpaAndRebuild: () -> Unit,
    onPushUpdatedSignedWorkflowAndRebuild: () -> Unit,
    onUploadAndroidKeystoreSecrets: (String, String, String, String, () -> Unit) -> Unit,
    onClearAndroidKeystoreError: () -> Unit,
    onPushUpdatedApkWorkflowAndRebuild: (Boolean, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val inspected = (uiState.inspectState as? RepoInspectState.Success)?.repo
    var runFilter by remember { mutableStateOf(RunHistoryFilter.ALL) }
    var showAppleCertDialog by remember { mutableStateOf(false) }
    var showAndroidKeystoreDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (inspected == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .padding(16.dp),
            ) {
                EmptySectionCard(
                    icon = Icons.Rounded.AccountTree,
                    title = "No repository connected",
                    subtitle = "Inspect any GitHub repository in Studio to open its live CI/CD status dashboard, APK & IPA build progress bars, and error logs.",
                    actionContent = {
                        Button(
                            onClick = onGoToStudio,
                            modifier = Modifier.testTag("runs_go_studio_button"),
                        ) {
                            Text("Go to Studio")
                        }
                    },
                )
            }
            return
        }

        val runs = inspected.recentRuns
        val latestRunId = runs.firstOrNull()?.id
        val trackedRun = runs.firstOrNull { it.id == uiState.selectedTrackedRunId } ?: runs.firstOrNull()
        val trackedJobs = trackedRun?.let { uiState.selectedRunJobs[it.id] }.orEmpty()
        val trackedSummary = remember(trackedRun, trackedJobs) {
            trackedRun?.let { CiStatusAnalyzer.summarizeRun(it, trackedJobs) }
        }

        val activeCount = remember(runs) {
            runs.count {
                val p = CiStatusAnalyzer.resolvePhase(it.status, it.conclusion)
                p == CiBuildPhase.RUNNING || p == CiBuildPhase.QUEUED
            }
        }
        val passedCount = remember(runs) {
            runs.count { CiStatusAnalyzer.resolvePhase(it.status, it.conclusion) == CiBuildPhase.SUCCESS }
        }
        val failedCount = remember(runs) {
            runs.count { CiStatusAnalyzer.resolvePhase(it.status, it.conclusion) == CiBuildPhase.FAILED }
        }

        val filteredRuns = remember(runs, runFilter) {
            when (runFilter) {
                RunHistoryFilter.ALL -> runs
                RunHistoryFilter.ACTIVE -> runs.filter {
                    val p = CiStatusAnalyzer.resolvePhase(it.status, it.conclusion)
                    p == CiBuildPhase.RUNNING || p == CiBuildPhase.QUEUED
                }
                RunHistoryFilter.FAILED -> runs.filter {
                    CiStatusAnalyzer.resolvePhase(it.status, it.conclusion) == CiBuildPhase.FAILED
                }
                RunHistoryFilter.PASSED -> runs.filter {
                    CiStatusAnalyzer.resolvePhase(it.status, it.conclusion) == CiBuildPhase.SUCCESS
                }
            }
        }

        val shouldShowLogTerminal = remember(trackedJobs, uiState.activeLogJobId) {
            uiState.activeLogJobId != null ||
                trackedJobs.any { it.conclusion.equals("failure", ignoreCase = true) }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CI/CD Build Monitor",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = inspected.slug.fullName,
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FilledTonalButton(
                        onClick = onRefresh,
                        enabled = !uiState.isRefreshingRuns,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_runs_button"),
                    ) {
                        if (uiState.isRefreshingRuns) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(id = R.string.cd_refresh),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync")
                    }
                }
            }

            item {
                CiSummaryMetricsStrip(
                    totalRuns = runs.size,
                    activeCount = activeCount,
                    passedCount = passedCount,
                    failedCount = failedCount,
                    autoPolling = uiState.preferences.autoPollRuns,
                    lastSyncedAtMillis = uiState.lastRunsSyncedAtMillis,
                )
            }

            if (trackedSummary != null) {
                item {
                    TrackedRunHeroCard(
                        summary = trackedSummary,
                        isLoadingJobs = uiState.loadingJobsRunId == trackedSummary.run.id,
                        isLatestRun = trackedSummary.run.id == latestRunId,
                        onJumpToLatest = { latestRunId?.let(onSelectTrackedRun) },
                        onOpenRunInBrowser = { onOpenUrl(trackedSummary.run.htmlUrl) },
                    )
                }

                item {
                    SectionHeaderRow(
                        title = "APK & IPA Build Status",
                        trailingText = "#${trackedSummary.run.runNumber}",
                    )
                }

                item {
                    ApkIpaBuildMatrix(
                        summary = trackedSummary,
                        isLoadingJobs = uiState.loadingJobsRunId == trackedSummary.run.id && trackedJobs.isEmpty(),
                        activeLogJobId = uiState.activeLogJobId,
                        onInspectJobLogs = { jobId -> onLoadJobLogs(jobId, false) },
                        onOpenPackages = onOpenPackages,
                    )
                }

                val appleCertFailed = trackedJobs.any { job ->
                    job.steps.any { step ->
                        step.conclusion.equals("failure", ignoreCase = true) &&
                            (step.name.contains("Apple", ignoreCase = true) ||
                                step.name.contains("Certificate", ignoreCase = true) ||
                                step.name.contains("Provisioning", ignoreCase = true))
                    }
                }
                if (appleCertFailed) {
                    item {
                        AppleCertificateFixCard(
                            hasGitHubToken = uiState.authenticatedUser != null,
                            installedSecretNames = uiState.installedSecretNames,
                            isBusy = uiState.isCommittingWorkflow || uiState.isTriggeringBuild,
                            onInstallCertificate = {
                                onClearAppleCertError()
                                showAppleCertDialog = true
                            },
                            onPushFixedWorkflow = onPushUpdatedSignedWorkflowAndRebuild,
                            onUseUnsignedIpa = onSwitchToUnsignedIpaAndRebuild,
                            onOpenTokenSettings = onGoToStudio,
                        )
                    }
                }

                val apkBuildFailed = trackedSummary.apkJob?.phase == CiBuildPhase.FAILED
                if (apkBuildFailed) {
                    item {
                        ApkBuildFixCard(
                            hasGitHubToken = uiState.authenticatedUser != null,
                            currentJavaVersion = uiState.workflowConfig.javaVersion,
                            isBusy = uiState.isCommittingWorkflow || uiState.isTriggeringBuild,
                            onUpdateAndRebuildApk = { onPushUpdatedApkWorkflowAndRebuild(false, null) },
                            onRebuildDebugApk = { onPushUpdatedApkWorkflowAndRebuild(true, null) },
                            onRebuildWithJdk21 = { onPushUpdatedApkWorkflowAndRebuild(false, "21") },
                            onInstallKeystore = {
                                onClearAndroidKeystoreError()
                                showAndroidKeystoreDialog = true
                            },
                            onOpenTokenSettings = onGoToStudio,
                        )
                    }
                }

                if (shouldShowLogTerminal && trackedJobs.isNotEmpty()) {
                    item {
                        BuildErrorLogTerminal(
                            jobs = trackedJobs,
                            activeJobId = uiState.activeLogJobId,
                            jobLogsByJobId = uiState.jobLogsByJobId,
                            onSelectJob = { jobId -> onLoadJobLogs(jobId, false) },
                            onRefreshLogs = { jobId -> onLoadJobLogs(jobId, true) },
                            onCopyLogs = onCopyLogs,
                            onOpenJobInBrowser = onOpenUrl,
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(2.dp))
                SectionHeaderRow(
                    title = "Workflows",
                    trailingText = "${inspected.workflows.size} configured",
                )
            }

            if (inspected.workflows.isEmpty()) {
                item {
                    EmptySectionCard(
                        icon = Icons.Rounded.PlayArrow,
                        title = "No GitHub Actions workflows found",
                        subtitle = "Generate and push RepoForge's APK & IPA workflow from the Pipeline tab to enable cloud builds.",
                        actionContent = {
                            Button(
                                onClick = onGoToWorkflowBuilder,
                                modifier = Modifier.testTag("runs_create_workflow_button"),
                            ) {
                                Text("Create APK & IPA Workflow")
                            }
                        },
                    )
                }
            } else {
                items(
                    items = inspected.workflows,
                    key = { "wf_${it.id}" },
                ) { workflow ->
                    WorkflowItemCard(
                        workflow = workflow,
                        isDispatching = uiState.isTriggeringBuild,
                        branch = uiState.workflowConfig.branch,
                        onTrigger = { onTriggerWorkflow(workflow.id, workflow.path) },
                        onOpenUrl = { onOpenUrl(workflow.htmlUrl) },
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeaderRow(
                    title = "Workflow Runs",
                    trailingText = "${filteredRuns.size} shown",
                )
            }

            if (runs.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RunHistoryFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                RunHistoryFilter.ALL -> runs.size
                                RunHistoryFilter.ACTIVE -> activeCount
                                RunHistoryFilter.FAILED -> failedCount
                                RunHistoryFilter.PASSED -> passedCount
                            }
                            FilterChip(
                                selected = runFilter == filter,
                                onClick = { runFilter = filter },
                                label = { Text("${filter.label} ($count)") },
                                modifier = Modifier.testTag("run_filter_${filter.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            if (filteredRuns.isEmpty()) {
                item {
                    EmptySectionCard(
                        icon = Icons.Rounded.HourglassTop,
                        title = if (runs.isEmpty()) "No workflow runs recorded" else "No ${runFilter.label.lowercase()} runs",
                        subtitle = if (runs.isEmpty()) {
                            "Trigger a workflow above or push a commit to start building APK and IPA outputs."
                        } else {
                            "Select All above to view every recorded workflow run."
                        },
                    )
                }
            } else {
                items(
                    items = filteredRuns,
                    key = { "run_${it.id}" },
                ) { run ->
                    WorkflowRunCard(
                        run = run,
                        jobs = uiState.selectedRunJobs[run.id],
                        isPinned = run.id == trackedRun?.id,
                        isLoadingJobs = uiState.loadingJobsRunId == run.id,
                        onPinToDashboard = { onSelectTrackedRun(run.id) },
                        onExpandJobs = { onLoadRunJobs(run.id) },
                        onInspectJobLogs = { jobId ->
                            onSelectTrackedRun(run.id)
                            onLoadJobLogs(jobId, false)
                        },
                        onCancelRun = { onCancelRun(run.id) },
                        onOpenRunPage = { onOpenUrl(run.htmlUrl) },
                    )
                }
            }
        }
    }

    if (showAppleCertDialog && inspected != null) {
        AppleCertificateDialog(
            repoFullName = inspected.slug.fullName,
            isUploading = uiState.isUploadingAppleCert,
            errorMessage = uiState.appleCertError,
            onDismiss = { showAppleCertDialog = false },
            onClearError = onClearAppleCertError,
            onInstallSecrets = { p12, password, profile ->
                onUploadAppleCertificateSecrets(p12, password, profile) {
                    showAppleCertDialog = false
                }
            },
            onUseUnsignedIpaInstead = onSwitchToUnsignedIpaAndRebuild,
        )
    }

    if (showAndroidKeystoreDialog && inspected != null) {
        AndroidKeystoreDialog(
            repoFullName = inspected.slug.fullName,
            isUploading = uiState.isUploadingAndroidKeystore,
            errorMessage = uiState.androidKeystoreError,
            onDismiss = { showAndroidKeystoreDialog = false },
            onClearError = onClearAndroidKeystoreError,
            onInstallKeystore = { keystoreB64, storePass, alias, keyPass ->
                onUploadAndroidKeystoreSecrets(keystoreB64, storePass, alias, keyPass) {
                    showAndroidKeystoreDialog = false
                }
            },
        )
    }
}

@Composable
private fun ApkBuildFixCard(
    hasGitHubToken: Boolean,
    currentJavaVersion: String,
    isBusy: Boolean,
    onUpdateAndRebuildApk: () -> Unit,
    onRebuildDebugApk: () -> Unit,
    onRebuildWithJdk21: () -> Unit,
    onInstallKeystore: () -> Unit,
    onOpenTokenSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("apk_build_fix_banner"),
        shape = MaterialTheme.shapes.large,
        color = StatusError.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    tint = StatusError,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Android APK Build Recovery",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = "Push RepoForge's updated APK workflow (Android SDK license setup, nested Gradle discovery, release-to-debug fallback) or rebuild directly as Debug APK.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = if (hasGitHubToken) onUpdateAndRebuildApk else onOpenTokenSettings,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("monitor_update_apk_workflow_button"),
                ) {
                    Text(
                        text = if (hasGitHubToken) "Fix & Rebuild APK" else "Connect GitHub Token",
                        maxLines = 1,
                    )
                }

                if (hasGitHubToken) {
                    FilledTonalButton(
                        onClick = onRebuildDebugApk,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("monitor_rebuild_debug_apk_button"),
                    ) {
                        Text("Build Debug APK", maxLines = 1)
                    }
                }
            }

            if (hasGitHubToken) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onInstallKeystore,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("monitor_install_android_keystore_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Install Keystore", maxLines = 1)
                    }

                    if (currentJavaVersion != "21") {
                        OutlinedButton(
                            onClick = onRebuildWithJdk21,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("monitor_switch_jdk21_button"),
                        ) {
                            Text("Try JDK 21", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleCertificateFixCard(
    hasGitHubToken: Boolean,
    installedSecretNames: Set<String>,
    isBusy: Boolean,
    onInstallCertificate: () -> Unit,
    onPushFixedWorkflow: () -> Unit,
    onUseUnsignedIpa: () -> Unit,
    onOpenTokenSettings: () -> Unit,
) {
    val allSecretsPresent = listOf(
        "APPLE_CERTIFICATE_BASE64",
        "APPLE_CERT_PASSWORD",
        "PROVISIONING_PROFILE_BASE64",
    ).all { it in installedSecretNames }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("apple_cert_fix_banner"),
        shape = MaterialTheme.shapes.large,
        color = StatusWarning.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = StatusWarning,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = if (allSecretsPresent) {
                        "Apple Certificate Secrets Found - Update Workflow Step"
                    } else {
                        "Apple Signing Certificate Required"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = if (allSecretsPresent) {
                    "Your repository already has Apple signing secrets, so your workflow may be missing macOS keychain partition permissions or ExportOptions.plist. Push the updated workflow or re-upload your .p12 certificate."
                } else {
                    "This build failed because APPLE_CERTIFICATE_BASE64 or PROVISIONING_PROFILE_BASE64 is missing or invalid. Upload your .p12 certificate and .mobileprovision profile below, or switch to an unsigned IPA."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = if (hasGitHubToken) onInstallCertificate else onOpenTokenSettings,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("monitor_install_apple_cert_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasGitHubToken) "Install Apple Cert" else "Connect GitHub Token", maxLines = 1)
                }

                if (allSecretsPresent) {
                    FilledTonalButton(
                        onClick = onPushFixedWorkflow,
                        enabled = !isBusy && hasGitHubToken,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("monitor_push_fixed_workflow_button"),
                    ) {
                        Text("Update & Rebuild", maxLines = 1)
                    }
                }
            }

            TextButton(
                onClick = onUseUnsignedIpa,
                enabled = !isBusy && hasGitHubToken,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monitor_switch_unsigned_ipa_button"),
            ) {
                Text("Build Unsigned IPA Instead (No Certificate Needed)")
            }
        }
    }
}

@Composable
private fun WorkflowItemCard(
    workflow: GitHubWorkflowDto,
    isDispatching: Boolean,
    branch: String,
    onTrigger: () -> Unit,
    onOpenUrl: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = workflow.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = workflow.path,
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onOpenUrl,
                modifier = Modifier.testTag("open_workflow_${workflow.id}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = stringResource(id = R.string.cd_open_browser),
                )
            }
            FilledTonalButton(
                onClick = onTrigger,
                enabled = !isDispatching,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("run_workflow_${workflow.id}"),
            ) {
                Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Run ($branch)", maxLines = 1)
            }
        }
    }
}

@Composable
private fun WorkflowRunCard(
    run: GitHubWorkflowRunDto,
    jobs: List<GitHubJobDto>?,
    isPinned: Boolean,
    isLoadingJobs: Boolean,
    onPinToDashboard: () -> Unit,
    onExpandJobs: () -> Unit,
    onInspectJobLogs: (Long) -> Unit,
    onCancelRun: () -> Unit,
    onOpenRunPage: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val phase = CiStatusAnalyzer.resolvePhase(run.status, run.conclusion)
    val isActive = phase == CiBuildPhase.RUNNING || phase == CiBuildPhase.QUEUED
    val cachedSummary = remember(run, jobs) {
        jobs?.let { CiStatusAnalyzer.summarizeRun(run, it) }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workflow_run_card_${run.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isPinned) 1.5.dp else 1.dp,
            color = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = run.displayTitle ?: run.name ?: "Build #${run.runNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "#${run.runNumber}  |  ${run.headBranch ?: "main"}  |  ${run.headSha?.take(7) ?: ""}",
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RunStatusPill(status = run.status, conclusion = run.conclusion)
            }

            if (cachedSummary != null && cachedSummary.totalSteps > 0) {
                val color = phaseToColor(cachedSummary.overallPhase)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${cachedSummary.completedSteps}/${cachedSummary.totalSteps} steps",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${(cachedSummary.overallProgress * 100f).roundToInt()}%",
                            style = MonoBadgeStyle,
                            color = color,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { cachedSummary.overallProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        expanded = !expanded
                        if (expanded && jobs == null) {
                            onExpandJobs()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_run_jobs_${run.id}"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (expanded) "Hide Steps" else "Job Steps", maxLines = 1)
                }

                if (!isPinned) {
                    OutlinedButton(
                        onClick = onPinToDashboard,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pin_run_${run.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PinDrop,
                            contentDescription = "Pin run to monitor",
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Monitor", maxLines = 1)
                    }
                }

                IconButton(
                    onClick = onOpenRunPage,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_run_logs_${run.id}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(id = R.string.cd_open_browser),
                        modifier = Modifier.size(18.dp),
                    )
                }

                if (isActive) {
                    IconButton(
                        onClick = onCancelRun,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cancel_run_${run.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cancel,
                            contentDescription = "Cancel run",
                            tint = StatusError,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (isLoadingJobs && jobs.isNullOrEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Loading job steps...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (jobs.isNullOrEmpty()) {
                        Text(
                            text = "No job telemetry returned yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        jobs.forEach { job ->
                            JobStepsBlock(
                                job = job,
                                onInspectLogs = { onInspectJobLogs(job.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JobStepsBlock(
    job: GitHubJobDto,
    onInspectLogs: () -> Unit,
) {
    val progressInfo = remember(job) { CiStatusAnalyzer.computeJobProgress(job) }
    val phaseColor = phaseToColor(progressInfo.phase)

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (progressInfo.totalSteps > 0) {
                        Text(
                            text = "${progressInfo.completedSteps}/${progressInfo.totalSteps} steps" +
                                (progressInfo.durationLabel?.let { "  |  $it" } ?: ""),
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                RunStatusPill(status = job.status, conclusion = job.conclusion)
            }

            LinearProgressIndicator(
                progress = { progressInfo.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = phaseColor,
                trackColor = MaterialTheme.colorScheme.surface,
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
            )

            job.steps.forEach { step ->
                val stepColor = when {
                    step.conclusion == "success" -> StatusSuccess
                    step.conclusion == "failure" -> StatusError
                    step.status == "in_progress" -> StatusRunning
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val stepIcon = when {
                    step.conclusion == "success" -> Icons.Rounded.CheckCircle
                    step.conclusion == "failure" -> Icons.Rounded.ErrorOutline
                    step.status == "in_progress" -> Icons.Rounded.Sync
                    else -> Icons.Rounded.HourglassTop
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = stepIcon,
                        contentDescription = null,
                        tint = stepColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${step.number}. ${step.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (step.conclusion == "failure") StatusError else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(
                    onClick = onInspectLogs,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("inspect_job_logs_${job.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = if (progressInfo.phase == CiBuildPhase.FAILED) StatusError else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (progressInfo.phase == CiBuildPhase.FAILED) "View Error Log" else "Stream Logs")
                }
            }
        }
    }
}
