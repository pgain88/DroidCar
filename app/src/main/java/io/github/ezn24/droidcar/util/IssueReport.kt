package io.github.ezn24.droidcar.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formats issue reports and writes them to a private, developer-only temporary file inside the app's
 * no-backup directory (owner-only permissions, never exported or opened in an external browser).
 */
object IssueReport {
    private const val TEMP_DIR_NAME = "dev_issues"

    enum class Kind {
        CONNECTION,
        BUG,
        FEATURE,
    }

    /** Field values; blank entries are omitted from the report. */
    data class Fields(
        val protocol: String = "",
        val car: String = "",
        val phone: String = "",
        val version: String = "",
        val logText: String = "",
    )

    fun format(
        kind: Kind,
        fields: Fields,
        timestamp: String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date()),
    ): String =
        buildString {
            appendLine("=== Developer Issue Report (${kind.name}) ===")
            appendLine("Generated: $timestamp")
            if (fields.protocol.isNotBlank()) appendLine("Protocol: ${fields.protocol}")
            if (fields.car.isNotBlank()) appendLine("Car: ${fields.car}")
            if (fields.phone.isNotBlank()) appendLine("Phone: ${fields.phone}")
            if (fields.version.isNotBlank()) appendLine("Version: ${fields.version}")
            if (kind != Kind.FEATURE && fields.logText.isNotBlank()) {
                appendLine()
                appendLine("--- Session Log ---")
                appendLine(fields.logText.trimEnd())
            }
        }

    fun writeTempReport(
        context: Context,
        kind: Kind,
        fields: Fields,
    ): File = writeTempReportToDir(File(context.noBackupFilesDir, TEMP_DIR_NAME), kind, fields)

    internal fun writeTempReportToDir(
        dir: File,
        kind: Kind,
        fields: Fields,
    ): File {
        if (!dir.exists()) {
            dir.mkdirs()
        }
        restrictToOwner(dir)
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "issue_${kind.name.lowercase(Locale.US)}_$ts.tmp")
        file.writeText(format(kind, fields), Charsets.UTF_8)
        restrictToOwner(file)
        return file
    }

    private fun restrictToOwner(target: File) {
        target.setReadable(false, false)
        target.setReadable(true, true)
        target.setWritable(false, false)
        target.setWritable(true, true)
        if (target.isDirectory) {
            target.setExecutable(false, false)
            target.setExecutable(true, true)
        }
    }

    /** Human-readable label for the selected protocol. */
    fun protocolLabel(name: String): String =
        when (name) {
            "CARPLAY" -> "CarPlay"
            "ANDROID_AUTO" -> "Android Auto"
            else -> ""
        }
}
