package io.github.ezn24.droidcar.bt

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import io.github.ezn24.droidcar.service.CarPlayService
import io.github.ezn24.droidcar.util.DebugFileLog

/**
 * Auto-connect when getting in the car / auto-teardown when leaving.
 *
 * **Why a manifest-registered receiver**: `ACTION_ACL_CONNECTED` / `ACTION_ACL_DISCONNECTED` are on the
 * implicit broadcast exception list (explicitly listed in the Android developer docs "Implicit broadcast exceptions"), so even if the
 * app process was killed, the moment the head unit Bluetooth connects it can start the process.
 *
 * **Why a foreground service may start**: Android 12+ restricts background FGS starts, and the exemption list has **no**
 * "Bluetooth broadcast" entry; this app can start because it holds `SYSTEM_ALERT_WINDOW` (the dim overlay / touch probe
 * need it), an official exemption (under targetSdk 34 only the permission must exist; Android 15+ additionally
 * requires a visible overlay window at that moment). Without the overlay permission `startForegroundService` throws
 * `ForegroundServiceStartNotAllowedException`; we only log it, and the user can open the app and connect once by hand
 * (that time a visible Activity exists, so no restriction applies).
 *
 * **Target filter**: the user-selected target head unit ([TargetDevicePrefs]) wins; with none selected we fall back to head unit name
 * keywords. ACL connections of headsets/watches do not trigger it by mistake.
 *
 * Audio note: auto-connect only pushes video, because AudioPlaybackCapture needs a MediaProjection grant token and
 * the system does not allow acquiring it silently without one (appops PROJECT_MEDIA is only one gate and yields no token).
 */
class CarBluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED &&
            action != BluetoothDevice.ACTION_ACL_DISCONNECTED
        ) {
            return
        }
        val device = deviceOf(intent) ?: return
        val app = context.applicationContext
        val hasBtConnect =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val linkAddress = if (hasBtConnect) runCatching { device.address }.getOrNull() else null
        val lowEnergy =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                intent.getIntExtra(BluetoothDevice.EXTRA_TRANSPORT, BluetoothDevice.TRANSPORT_BREDR) == BluetoothDevice.TRANSPORT_LE
        if (linkAddress != null && !lowEnergy) {
            // CarPlay: who calls whom depends on when this link came up
            val orders = LinkOrders.of(app)
            if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                orders.linkUp(linkAddress)
                val kind = if (hasBtConnect) runCatching { device.bluetoothClass }.getOrNull() else null
                if (!AutoCandidates.isPersonal(kind?.majorDeviceClass, kind?.deviceClass)) {
                    io.github.ezn24.droidcar.bt.capture.BluetoothCapture
                        .onCarLinked(app, linkAddress)
                }
            } else {
                orders.linkDown(linkAddress)
                val chosen = TargetDevicePrefs.get(app)
                if (chosen != null && TargetDevicePrefs.matches(chosen, linkAddress)) {
                    io.github.ezn24.droidcar.bt.capture.BluetoothCapture
                        .onSetback(app)
                }
            }
            val target = TargetDevicePrefs.get(app)
            if (action == BluetoothDevice.ACTION_ACL_CONNECTED && (target == null || TargetDevicePrefs.matches(target, linkAddress))) {
                Discoverable.linkUp()
            }
            io.github.ezn24.droidcar.SessionController
                .nudgeBluetooth()
        }
        // A running Android Auto wait polls for a connected head unit every 5 s: look now instead (the car's ACL usually
        // comes up seconds after the user pressed connect, 2026-12-06)
        if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            io.github.ezn24.droidcar.aa.AndroidAutoController
                .nudge()
        }
        // These accesses need BLUETOOTH_CONNECT; give up when not granted (cannot tell whether it is the target head unit)
        if (!hasBtConnect) return
        val address = runCatching { device.address }.getOrNull() ?: return
        val name = runCatching { device.name }.getOrNull()

        if (!isCarDevice(app, address, name)) {
            // Low energy links are watches, tags and passers-by: they filled a drive's log (2026-12-09)
            if (!lowEnergy) DebugFileLog.append(app, "AUTO: ignoring non-car Bluetooth ${name ?: "?"} ($address)")
            return
        }

        if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            if (AutoConnectPrefs.autoLaunchApp(app)) {
                launchMainActivity(app, address, name)
            }
            if (!AutoConnectPrefs.enabled(app)) return
            DebugFileLog.append(app, "AUTO: car Bluetooth connected ${name ?: "?"} ($address), auto-starting session")
            runCatching {
                context.startForegroundService(
                    Intent(context, CarPlayService::class.java)
                        .setAction(CarPlayService.ACTION_AUTO_START_SESSION)
                        .putExtra(CarPlayService.EXTRA_CAR_ADDRESS, address),
                )
            }.onFailure { error ->
                DebugFileLog.append(
                    app,
                    "AUTO: auto-start blocked by the system (${error.javaClass.simpleName}: ${error.message})" +
                        "; grant \"Display over other apps\" and retry, or open the app and connect once by hand",
                )
            }
        } else {
            if (!AutoConnectPrefs.enabled(app)) return
            DebugFileLog.append(app, "AUTO: car Bluetooth disconnected ${name ?: "?"} ($address), notifying session service")
            // While a session runs the service is the foreground process so startService is allowed; if not running there was no
            // session anyway
            runCatching {
                context.startService(
                    Intent(context, CarPlayService::class.java)
                        .setAction(CarPlayService.ACTION_AUTO_STOP_SESSION),
                )
            }
        }
    }

    private fun deviceOf(intent: Intent): BluetoothDevice? =
        IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)

    private fun isCarDevice(
        context: Context,
        address: String,
        name: String?,
    ): Boolean {
        val target = TargetDevicePrefs.get(context)
        if (target != null) return TargetDevicePrefs.matches(target, address)
        val label = name ?: return false
        return CAR_KEYWORDS.any { label.contains(it, ignoreCase = true) }
    }

    companion object {
        private const val LAUNCH_COOLDOWN_MS = 10_000L

        @Volatile
        private var lastLaunchAt = 0L

        /** Fallback when no target head unit is selected: common head unit Bluetooth name keywords (real cars + test bench). */
        val CAR_KEYWORDS =
            listOf(
                "UCONNECT",
                "RAM",
                "DODGE",
                "CHRYSLER",
                "JEEP",
                "BMW",
                "MINI",
                "AUDI",
                "PORSCHE",
                "MERCEDES",
                "BENZ",
                "VOLVO",
                "FORD",
                "SYNC",
                "CHEVY",
                "CHEVROLET",
                "TOYOTA",
                "HONDA",
                "NISSAN",
                "HYUNDAI",
                "KIA",
                "MAZDA",
                "SUBARU",
                "VOLKSWAGEN",
                "CARPLAY",
                "ANDROID AUTO",
                "CARLINK",
                "MULTIMEDIA",
            )

        internal fun launchMainActivity(
            context: Context,
            address: String,
            name: String?,
        ) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastLaunchAt < LAUNCH_COOLDOWN_MS) return
            lastLaunchAt = now
            val intent =
                Intent(context, io.github.ezn24.droidcar.MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                    )
                    putExtra(CarPlayService.EXTRA_CAR_ADDRESS, address)
                }
            runCatching {
                context.startActivity(intent)
                DebugFileLog.append(context, "AUTO: launched DroidCar UI for ${name ?: "?"} ($address)")
            }.onFailure { error ->
                DebugFileLog.append(
                    context,
                    "AUTO: auto-launch blocked (${error.javaClass.simpleName}: ${error.message}); " +
                        "grant \"Display over other apps\" to allow launching from background",
                )
            }
        }
    }
}
