package com.example

import com.example.data.remote.GitHubJobDto
import com.example.data.remote.GitHubStepDto
import com.example.data.remote.GitHubWorkflowRunDto
import com.example.domain.BuildTargetKind
import com.example.domain.CiBuildPhase
import com.example.domain.CiStatusAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CiStatusAnalyzerTest {

    @Test
    fun `classifyJobTarget maps android and ios jobs accurately`() {
        assertEquals(BuildTargetKind.APK, CiStatusAnalyzer.classifyJobTarget("Build Android APK", "ubuntu-latest"))
        assertEquals(BuildTargetKind.APK, CiStatusAnalyzer.classifyJobTarget("build_apk", null))
        assertEquals(BuildTargetKind.IPA, CiStatusAnalyzer.classifyJobTarget("Build iOS IPA", "macos-14"))
        assertEquals(BuildTargetKind.IPA, CiStatusAnalyzer.classifyJobTarget("Archive", "macos-latest"))
        assertEquals(BuildTargetKind.OTHER, CiStatusAnalyzer.classifyJobTarget("Lint & Test", "ubuntu-latest"))
    }

    @Test
    fun `summarizeRun calculates step progress and isolates apk and ipa jobs`() {
        val run = GitHubWorkflowRunDto(
            id = 100L,
            name = "RepoForge Build",
            status = "in_progress",
            conclusion = null,
            headBranch = "main",
            headSha = "abcdef123456",
            event = "workflow_dispatch",
            htmlUrl = "https://github.com/org/app/actions/runs/100",
            createdAt = "2026-12-06T12:00:00Z",
            runNumber = 42,
        )
        val apkJob = GitHubJobDto(
            id = 201L,
            name = "Build Android APK",
            status = "completed",
            conclusion = "success",
            runnerName = "ubuntu-latest",
            steps = listOf(
                GitHubStepDto(name = "Checkout", status = "completed", conclusion = "success", number = 1),
                GitHubStepDto(name = "Assemble APK", status = "completed", conclusion = "success", number = 2),
            ),
        )
        val ipaJob = GitHubJobDto(
            id = 202L,
            name = "Build iOS IPA",
            status = "in_progress",
            conclusion = null,
            runnerName = "macos-14",
            steps = listOf(
                GitHubStepDto(name = "Checkout", status = "completed", conclusion = "success", number = 1),
                GitHubStepDto(name = "Archive Xcode", status = "in_progress", conclusion = null, number = 2),
                GitHubStepDto(name = "Export IPA", status = "queued", conclusion = null, number = 3),
                GitHubStepDto(name = "Upload", status = "queued", conclusion = null, number = 4),
            ),
        )

        val summary = CiStatusAnalyzer.summarizeRun(run, listOf(apkJob, ipaJob))

        assertEquals(CiBuildPhase.RUNNING, summary.overallPhase)
        assertEquals(3, summary.completedSteps)
        assertEquals(6, summary.totalSteps)
        assertEquals(0.5f, summary.overallProgress, 0.01f)
        assertNotNull(summary.apkJob)
        assertNotNull(summary.ipaJob)
        assertEquals(CiBuildPhase.SUCCESS, summary.apkJob?.phase)
        assertEquals(1.0f, summary.apkJob?.progress ?: 0f, 0.01f)
        assertEquals(CiBuildPhase.RUNNING, summary.ipaJob?.phase)
        assertEquals(0.25f, summary.ipaJob?.progress ?: 0f, 0.01f)
        assertEquals("2. Archive Xcode", summary.ipaJob?.activeStepName)
    }

    @Test
    fun `parseGitHubJobLogs strips timestamps and ansi codes while extracting error lines`() {
        val raw = """
            2026-12-06T12:01:02.1234567Z [32m> Task :app:compileReleaseKotlin[0m
            2026-12-06T12:01:05.0000000Z ##[error]Execution failed for task ':app:compileReleaseKotlin'.
            2026-12-06T12:01:05.0001000Z e: file:///app/Main.kt:12:5 Unresolved reference: missingSymbol
            2026-12-06T12:01:05.0002000Z ##[error]Process completed with exit code 1.
        """.trimIndent()
            .replace("[32m", "\u001B[32m")
            .replace("[0m", "\u001B[0m")

        val parsed = CiStatusAnalyzer.parseGitHubJobLogs(jobId = 999L, rawLogs = raw)

        assertEquals(999L, parsed.jobId)
        assertEquals(4, parsed.totalLineCount)
        assertFalse(parsed.errorLines.isEmpty())
        assertTrue(parsed.errorLines.any { it.contains("Execution failed for task") })
        assertTrue(parsed.errorLines.any { it.contains("Process completed with exit code 1.") })
        assertFalse(parsed.tailLines.any { it.contains("\u001B") })
        assertFalse(parsed.tailLines.any { it.startsWith("2026-12-06T") })
    }
}
