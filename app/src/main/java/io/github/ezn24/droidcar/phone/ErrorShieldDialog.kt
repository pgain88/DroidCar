package io.github.ezn24.droidcar.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ezn24.droidcar.util.ErrorShield
import io.github.ezn24.droidcar.util.IssueReport
import io.github.ezn24.droidcar.util.PhoneClipboard

/**
 * In-app anti-crash error dialog shown whenever [ErrorShield] intercepts an uncaught exception
 * or guarded runtime failure so the user sees a clear message instead of a silent crash.
 */
@Composable
fun ErrorShieldDialog() {
    val error by ErrorShield.activeError.collectAsState()
    val current = error ?: return
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = { ErrorShield.dismissActive() },
        title = {
            Text(
                if (current.fatal) "Recovered from unexpected error" else "Something went wrong",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${current.summary} (${current.source})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (current.stackTrace.isNotBlank()) {
                    val scroll = rememberScrollState()
                    Text(
                        current.stackTrace,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHighest,
                                    RoundedCornerShape(8.dp),
                                )
                                .verticalScroll(scroll)
                                .padding(8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { ErrorShield.dismissActive() }) {
                Text("Dismiss")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        PhoneClipboard.copy(context, "DroidCar Error", current.toReportText())
                    },
                ) { Text("Copy") }
                TextButton(
                    onClick = {
                        runCatching {
                            IssueReport.writeTempReport(
                                context,
                                IssueReport.Kind.BUG,
                                IssueReport.Fields(
                                    protocol = "CarPlay/AA",
                                    car = current.source,
                                    logText = current.toReportText(),
                                ),
                            )
                        }
                        ErrorShield.dismissActive()
                    },
                ) { Text("Save Log") }
            }
        },
    )
}
