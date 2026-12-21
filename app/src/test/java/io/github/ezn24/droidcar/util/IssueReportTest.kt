package io.github.ezn24.droidcar.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IssueReportTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun connectionReportIncludesMetadataAndLog() {
        val text =
            IssueReport.format(
                IssueReport.Kind.CONNECTION,
                IssueReport.Fields(
                    protocol = IssueReport.protocolLabel("ANDROID_AUTO"),
                    car = "Ram 1500 Uconnect",
                    phone = "Pixel 9, Android 15",
                    version = "1.48",
                    logText = "sample log line",
                ),
                timestamp = "2026-12-20 12:00:00 +0000",
            )
        assertTrue(text.contains("CONNECTION"))
        assertTrue(text.contains("Protocol: Android Auto"))
        assertTrue(text.contains("Car: Ram 1500 Uconnect"))
        assertTrue(text.contains("Version: 1.48"))
        assertTrue(text.contains("sample log line"))
    }

    @Test
    fun blankFieldsAreOmitted() {
        val text =
            IssueReport.format(
                IssueReport.Kind.BUG,
                IssueReport.Fields(phone = "Pixel 9, Android 15"),
                timestamp = "2026-12-20 12:00:00 +0000",
            )
        assertFalse(text.contains("Protocol:"))
        assertFalse(text.contains("Car:"))
        assertTrue(text.contains("Phone: Pixel 9, Android 15"))
    }

    @Test
    fun featureReportOmitsLog() {
        val text =
            IssueReport.format(
                IssueReport.Kind.FEATURE,
                IssueReport.Fields(car = "Ram 1500", logText = "should not appear"),
                timestamp = "2026-12-20 12:00:00 +0000",
            )
        assertTrue(text.contains("Car: Ram 1500"))
        assertFalse(text.contains("should not appear"))
    }

    @Test
    fun writeTempReportCreatesPrivateFile() {
        val dir = tempFolder.newFolder("dev_issues")
        val file =
            IssueReport.writeTempReportToDir(
                dir,
                IssueReport.Kind.BUG,
                IssueReport.Fields(protocol = "CarPlay", logText = "diag line"),
            )
        assertTrue(file.exists())
        assertTrue(file.name.endsWith(".tmp"))
        assertTrue(file.readText().contains("diag line"))
    }

    @Test
    fun protocolLabelSupportsOnlyRetainedProtocols() {
        assertEquals("CarPlay", IssueReport.protocolLabel("CARPLAY"))
        assertEquals("Android Auto", IssueReport.protocolLabel("ANDROID_AUTO"))
        assertEquals("", IssueReport.protocolLabel("CARLIFE"))
        assertEquals("", IssueReport.protocolLabel("CARLINK"))
    }
}
