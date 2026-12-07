package com.example.domain

import com.example.data.remote.GitHubJobDto
import com.example.data.remote.GitHubWorkflowRunDto
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class BuildTargetKind {
    APK,
    IPA,
    OTHER,
}

enum class CiBuildPhase {
    QUEUED,
    RUNNING,
    SUCCESS,
    FAILED,
    CANCELLED,
    SKIPPED,
    IDLE,
}

data class JobProgressInfo(
    val job: GitHubJobDto,
    val targetKind: BuildTargetKind,
    val phase: CiBuildPhase,
    val completedSteps: Int,
    val totalSteps: Int,
    val progress: Float,
    val activeStepName: String?,
    val failedStepNames: List<String>,
    val durationLabel: String?,
)

data class RunProgressSummary(
    val run: GitHubWorkflowRunDto,
    val overallPhase: CiBuildPhase,
    val overallProgress: Float,
    val completedSteps: Int,
    val totalSteps: Int,
    val apkJob: JobProgressInfo?,
    val ipaJob: JobProgressInfo?,
    val otherJobs: List<JobProgressInfo>,
    val durationLabel: String?,
) {
    val allJobs: List<JobProgressInfo>
        get() = listOfNotNull(apkJob, ipaJob) + otherJobs
}

data class ParsedJobLogs(
    val jobId: Long,
    val errorLines: List<String>,
    val tailLines: List<String>,
    val totalLineCount: Int,
    val truncated: Boolean,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
)

object CiStatusAnalyzer {

    private val ansiEscapeRegex = Regex("\u001B\\[[0-9;?]*[A-Za-z]")
    private val leadingTimestampRegex = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?Z\\s*")
    private val errorPatternRegex = Regex(
        pattern = "(##\\[error\\]|\\bFAILURE:\\b|Execution failed|BUILD FAILED|\\bException\\b|\\bfatal error:|\\bxcodebuild: error|\\bError:\\b|\\berror:|Could not resolve|Could not find|Undefined symbol|Process completed with exit code [1-9]\\d*|npm ERR!|E/AndroidRuntime)",
        option = RegexOption.IGNORE_CASE,
    )

    fun classifyJobTarget(jobName: String, runnerName: String? = null): BuildTargetKind {
        val lowerName = jobName.lowercase(Locale.ROOT)
        val lowerRunner = runnerName?.lowercase(Locale.ROOT).orEmpty()
        return when {
            lowerName.contains("apk") || lowerName.contains("android") -> BuildTargetKind.APK
            lowerName.contains("ipa") || lowerName.contains("ios") || lowerName.contains("xcode") -> BuildTargetKind.IPA
            lowerRunner.contains("macos") -> BuildTargetKind.IPA
            else -> BuildTargetKind.OTHER
        }
    }

    fun resolvePhase(status: String?, conclusion: String?): CiBuildPhase {
        val normStatus = status?.lowercase(Locale.ROOT).orEmpty()
        val normConclusion = conclusion?.lowercase(Locale.ROOT).orEmpty()
        return when {
            normStatus == "queued" || normStatus == "waiting" || normStatus == "requested" || normStatus == "pending" ->
                CiBuildPhase.QUEUED
            normStatus == "in_progress" ->
                CiBuildPhase.RUNNING
            normConclusion == "success" ->
                CiBuildPhase.SUCCESS
            normConclusion == "failure" || normConclusion == "timed_out" || normConclusion == "startup_failure" ->
                CiBuildPhase.FAILED
            normConclusion == "cancelled" ->
                CiBuildPhase.CANCELLED
            normConclusion == "skipped" || normConclusion == "neutral" ->
                CiBuildPhase.SKIPPED
            normStatus.isNotBlank() ->
                CiBuildPhase.RUNNING
            else ->
                CiBuildPhase.IDLE
        }
    }

    fun computeJobProgress(job: GitHubJobDto, nowMillis: Long = System.currentTimeMillis()): JobProgressInfo {
        val phase = resolvePhase(job.status, job.conclusion)
        val target = classifyJobTarget(job.name, job.runnerName)
        val total = job.steps.size
        val completed = job.steps.count {
            it.status.equals("completed", ignoreCase = true) || !it.conclusion.isNullOrBlank()
        }

        val progress = when (phase) {
            CiBuildPhase.QUEUED, CiBuildPhase.IDLE -> 0f
            CiBuildPhase.SUCCESS, CiBuildPhase.SKIPPED -> 1f
            CiBuildPhase.FAILED, CiBuildPhase.CANCELLED -> {
                if (total > 0) (completed.toFloat() / total.toFloat()).coerceIn(0.08f, 1f) else 1f
            }
            CiBuildPhase.RUNNING -> {
                if (total > 0) (completed.toFloat() / total.toFloat()).coerceIn(0.05f, 0.95f) else 0.1f
            }
        }

        val runningStep = job.steps.firstOrNull { it.status.equals("in_progress", ignoreCase = true) }
        val failedSteps = job.steps
            .filter { it.conclusion.equals("failure", ignoreCase = true) }
            .map { "${it.number}. ${it.name}" }

        val activeStepName = when {
            runningStep != null -> "${runningStep.number}. ${runningStep.name}"
            failedSteps.isNotEmpty() -> failedSteps.first()
            else -> job.steps.lastOrNull { it.status.equals("completed", ignoreCase = true) }
                ?.let { "${it.number}. ${it.name}" }
                ?: job.steps.firstOrNull()?.let { "${it.number}. ${it.name}" }
        }

        val duration = formatDuration(job.startedAt, job.completedAt, nowMillis, isActive = phase == CiBuildPhase.RUNNING)

        return JobProgressInfo(
            job = job,
            targetKind = target,
            phase = phase,
            completedSteps = completed,
            totalSteps = total,
            progress = progress,
            activeStepName = activeStepName,
            failedStepNames = failedSteps,
            durationLabel = duration,
        )
    }

    fun summarizeRun(
        run: GitHubWorkflowRunDto,
        jobs: List<GitHubJobDto>,
        nowMillis: Long = System.currentTimeMillis(),
    ): RunProgressSummary {
        val jobInfos = jobs.map { computeJobProgress(it, nowMillis) }
        val apkJob = jobInfos.firstOrNull { it.targetKind == BuildTargetKind.APK }
        val ipaJob = jobInfos.firstOrNull { it.targetKind == BuildTargetKind.IPA }
        val otherJobs = jobInfos.filter { it !== apkJob && it !== ipaJob }

        val overallPhase = resolvePhase(run.status, run.conclusion)
        val totalSteps = jobInfos.sumOf { it.totalSteps }
        val completedSteps = jobInfos.sumOf { it.completedSteps }

        val overallProgress = when {
            overallPhase == CiBuildPhase.QUEUED || overallPhase == CiBuildPhase.IDLE -> 0f
            overallPhase == CiBuildPhase.SUCCESS || overallPhase == CiBuildPhase.SKIPPED -> 1f
            totalSteps > 0 -> {
                val raw = completedSteps.toFloat() / totalSteps.toFloat()
                if (overallPhase == CiBuildPhase.RUNNING) raw.coerceIn(0.05f, 0.96f) else raw.coerceIn(0.08f, 1f)
            }
            overallPhase == CiBuildPhase.FAILED || overallPhase == CiBuildPhase.CANCELLED -> 1f
            else -> 0.12f
        }

        val endIso = if (overallPhase == CiBuildPhase.RUNNING || overallPhase == CiBuildPhase.QUEUED) null else run.updatedAt
        val durationLabel = formatDuration(
            startIso = run.createdAt,
            endIso = endIso,
            nowMillis = nowMillis,
            isActive = overallPhase == CiBuildPhase.RUNNING || overallPhase == CiBuildPhase.QUEUED,
        )

        return RunProgressSummary(
            run = run,
            overallPhase = overallPhase,
            overallProgress = overallProgress,
            completedSteps = completedSteps,
            totalSteps = totalSteps,
            apkJob = apkJob,
            ipaJob = ipaJob,
            otherJobs = otherJobs,
            durationLabel = durationLabel,
        )
    }

    fun parseGitHubJobLogs(
        jobId: Long,
        rawLogs: String,
        truncated: Boolean = false,
        maxErrorLines: Int = 80,
        maxTailLines: Int = 180,
    ): ParsedJobLogs {
        val rawLines = rawLogs.lineSequence()
            .map { line ->
                line.replace(ansiEscapeRegex, "")
                    .replace(leadingTimestampRegex, "")
                    .trimEnd()
            }
            .filter { it.isNotBlank() }
            .toList()

        val errorIndices = linkedSetOf<Int>()
        rawLines.forEachIndexed { index, line ->
            if (errorPatternRegex.containsMatchIn(line)) {
                if (index > 0) errorIndices.add(index - 1)
                errorIndices.add(index)
                if (index + 1 < rawLines.size) errorIndices.add(index + 1)
            }
        }

        val errorLines = errorIndices
            .map { rawLines[it] }
            .takeLast(maxErrorLines)

        val tailLines = rawLines.takeLast(maxTailLines)

        return ParsedJobLogs(
            jobId = jobId,
            errorLines = errorLines,
            tailLines = tailLines,
            totalLineCount = rawLines.size,
            truncated = truncated,
        )
    }

    fun formatDuration(
        startIso: String?,
        endIso: String?,
        nowMillis: Long = System.currentTimeMillis(),
        isActive: Boolean = false,
    ): String? {
        val startMs = parseGitHubIsoMillis(startIso) ?: return null
        val endMs = if (isActive || endIso.isNullOrBlank()) {
            nowMillis
        } else {
            parseGitHubIsoMillis(endIso) ?: nowMillis
        }
        val diffSeconds = ((endMs - startMs) / 1000L).coerceAtLeast(0L)
        val minutes = diffSeconds / 60L
        val seconds = diffSeconds % 60L
        val hours = minutes / 60L
        return when {
            hours > 0 -> "${hours}h ${minutes % 60}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    private fun parseGitHubIsoMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val normalized = iso.replace(Regex("\\.\\d+Z$"), "Z")
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.parse(normalized)?.time
        }.getOrNull()
    }
}
