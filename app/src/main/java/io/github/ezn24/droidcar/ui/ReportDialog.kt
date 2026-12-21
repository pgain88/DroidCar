package io.github.ezn24.droidcar.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.ezn24.droidcar.R
import io.github.ezn24.droidcar.SessionController
import io.github.ezn24.droidcar.bt.TargetDevicePrefs
import io.github.ezn24.droidcar.cars.KnownCars
import io.github.ezn24.droidcar.iap2.HeadUnitIdentity
import io.github.ezn24.droidcar.launcher.settings.ConnectProtocol
import io.github.ezn24.droidcar.launcher.settings.ConnectProtocolPrefs
import io.github.ezn24.droidcar.phone.ui.DialogButton
import io.github.ezn24.droidcar.phone.ui.DialogSheet
import io.github.ezn24.droidcar.phone.ui.SettingsGroup
import io.github.ezn24.droidcar.phone.ui.SettingsItem
import io.github.ezn24.droidcar.phone.ui.ToggleSwitch
import io.github.ezn24.droidcar.util.Bg
import io.github.ezn24.droidcar.util.IssueReport
import io.github.ezn24.droidcar.util.LogExporter
import io.github.ezn24.droidcar.util.LogRedactor

/**
 * Generates a private, developer-only temporary issue report file inside app-private no-backup storage.
 * Bluetooth addresses and Wi-Fi / Bluetooth names are redacted by default ([LogRedactor]).
 */
object ReportDialog {
    private const val LOG_MAX_CHARS = 120_000

    fun show(
        activity: Activity,
        snack: (String) -> Unit,
    ) {
        ComposeDialogs.show(activity) { dismiss ->
            io.github.ezn24.droidcar.phone.ui.PhoneTheme(pureBlack = PhoneTheme.pureBlack(activity)) {
                ReportSheet(
                    onPick = { kind, hide ->
                        dismiss()
                        start(activity, kind, hide, snack)
                    },
                    onCancel = dismiss,
                )
            }
        }
    }

    @Composable
    private fun ReportSheet(
        onPick: (IssueReport.Kind, Boolean) -> Unit,
        onCancel: () -> Unit,
    ) {
        var hide by rememberSaveable { mutableStateOf(true) }
        val res = stringResource(R.string.report_title)
        DialogSheet(
            title = res,
            message = stringResource(R.string.report_message),
            actions = {
                DialogButton(
                    stringResource(android.R.string.cancel),
                    onCancel,
                )
            },
        ) {
            val pad = Modifier.padding(horizontal = 16.dp)

            fun kindRow(
                kind: IssueReport.Kind,
                title: Int,
                subtitle: Int,
                icon: Int,
            ): @Composable (Shape) -> Unit =
                { shape ->
                    SettingsItem(
                        stringResource(title),
                        { onPick(kind, hide) },
                        icon = icon,
                        subtitle = stringResource(subtitle),
                        shape = shape,
                    )
                }
            SettingsGroup(
                listOf(
                    kindRow(
                        IssueReport.Kind.CONNECTION,
                        R.string.report_connection,
                        R.string.report_connection_sub,
                        R.drawable.ic_bluetooth,
                    ),
                    kindRow(
                        IssueReport.Kind.BUG,
                        R.string.report_bug,
                        R.string.report_bug_sub,
                        R.drawable.ic_pulse,
                    ),
                    kindRow(
                        IssueReport.Kind.FEATURE,
                        R.string.report_feature,
                        R.string.report_feature_sub,
                        R.drawable.ic_sparkle,
                    ),
                ),
                modifier = pad,
            )
            Spacer(Modifier.height(12.dp))
            SettingsItem(
                stringResource(R.string.report_hide_private),
                { hide = !hide },
                modifier = pad,
                icon = R.drawable.ic_shizuku_shield,
                subtitle = stringResource(R.string.report_hide_private_sub),
                trailing = {
                    ToggleSwitch(hide, { hide = it })
                },
            )
        }
    }

    private fun start(
        activity: Activity,
        kind: IssueReport.Kind,
        hide: Boolean,
        snack: (String) -> Unit,
    ) {
        val app = activity.applicationContext
        val buffer = SessionController.logText()
        Bg.run("report") {
            val protocol = ConnectProtocolPrefs.get(app)
            val car = carText(activity, hide, protocol)
            val log =
                if (kind != IssueReport.Kind.FEATURE) {
                    val raw = LogExporter.text(app, buffer)
                    val processed =
                        if (hide) LogRedactor.redact(raw, wifiNames(activity), deviceNames(activity)) else raw
                    if (processed.length > LOG_MAX_CHARS) processed.takeLast(LOG_MAX_CHARS) else processed
                } else {
                    ""
                }
            val fields =
                IssueReport.Fields(
                    protocol = IssueReport.protocolLabel(protocol.name),
                    car = car,
                    phone = phoneText(),
                    version = versionName(activity),
                    logText = log,
                )
            val saved =
                runCatching { IssueReport.writeTempReport(app, kind, fields) }
                    .onFailure {
                        SessionController.appendLog("REPORT: failed to save private temp report - ${it.message}")
                    }.getOrNull()
            if (saved != null) {
                SessionController.appendLog(
                    "REPORT: ${kind.name.lowercase()} temp report saved (${saved.name}, ${saved.length()} bytes, " +
                        if (hide) "private details hidden)" else "raw)",
                )
            }
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                snack(
                    if (saved != null) {
                        activity.getString(R.string.report_saved_private)
                    } else {
                        activity.getString(R.string.report_save_failed)
                    },
                )
            }
        }
    }

    private fun carText(
        activity: Activity,
        hide: Boolean,
        protocol: ConnectProtocol,
    ): String {
        val cars = KnownCars.list(activity)
        val target = TargetDevicePrefs.get(activity)
        val car =
            target?.let { t ->
                cars.filter { it.key.equals(t.address, ignoreCase = true) }.let { m ->
                    m.firstOrNull { it.protocol == protocol } ?: m.firstOrNull()
                }
            }
                ?: KnownCars.selectedCar(activity)
                ?: cars.firstOrNull { it.protocol == protocol }
                ?: cars.firstOrNull()
        val detail =
            car?.detail?.takeIf { it.isNotBlank() }
                ?: HeadUnitIdentity.last
                    .takeIf { protocol == ConnectProtocol.CARPLAY }
                    .orEmpty()
        if (hide) return detail
        val name = car?.name?.takeIf { it.isNotBlank() && !it.startsWith("wifi:") } ?: target?.name.orEmpty()
        return when {
            detail.isEmpty() -> name
            name.isEmpty() || detail.contains(name) -> detail
            else -> "$detail ($name)"
        }
    }

    private fun wifiNames(activity: Activity): List<String> =
        listOfNotNull(SessionController.lastCarWifiSsid) +
            KnownCars.list(activity).mapNotNull { car ->
                car.key.removePrefix("wifi:").takeIf { car.key.startsWith("wifi:") }
            }

    private fun deviceNames(activity: Activity): List<String> {
        val names = ArrayList<String>()
        KnownCars.list(activity).forEach { names += it.name }
        TargetDevicePrefs.get(activity)?.name?.let { names += it }
        val hasConnect =
            ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        if (hasConnect) {
            runCatching {
                activity
                    .getSystemService(android.bluetooth.BluetoothManager::class.java)
                    ?.adapter
                    ?.bondedDevices
                    ?.forEach { device -> device.name?.let { names += it } }
            }
        }
        return names
    }

    private fun phoneText(): String {
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model =
            if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) {
                Build.MODEL
            } else {
                "$maker ${Build.MODEL}"
            }
        return "$model, Android ${Build.VERSION.RELEASE}"
    }

    private fun versionName(activity: Activity): String =
        runCatching {
            val pm = activity.packageManager
            val info =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(activity.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(activity.packageName, 0)
                }
            info.versionName.orEmpty()
        }.getOrDefault("")
}
