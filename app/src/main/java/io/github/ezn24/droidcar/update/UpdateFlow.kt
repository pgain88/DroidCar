package io.github.ezn24.droidcar.update

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.ProgressBar
import io.github.ezn24.droidcar.BuildConfig
import io.github.ezn24.droidcar.R
import io.github.ezn24.droidcar.legal.DisclaimerPrefs
import io.github.ezn24.droidcar.legal.needsDisclaimerAtLaunch
import io.github.ezn24.droidcar.setup.SetupPrefs
import io.github.ezn24.droidcar.ui.DarkMessageDialog
import io.github.ezn24.droidcar.ui.UiStrings
import io.github.ezn24.droidcar.util.Bg
import io.github.ezn24.droidcar.util.SessionHooks
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages the in-app update check, dialog presentation, unknown-sources prompt, and APK download/install flow
 * so [io.github.ezn24.droidcar.MainActivity] stays focused on session UI.
 */
internal class UpdateFlow(
    private val activity: Activity,
    private val log: (String) -> Unit,
    private val snack: (String, Long) -> Unit,
) {
    private var autoTried = false

    /** Once per process, on the first resume: only release builds, after setup and disclaimer, never during a session. */
    fun maybeAutoCheck() {
        if (autoTried) return
        autoTried = true
        if (BuildConfig.DEBUG || activity.packageName.endsWith(".rd")) return
        if (!SetupPrefs.done(activity) ||
            needsDisclaimerAtLaunch(DisclaimerPrefs.acceptedVersion(activity), DisclaimerPrefs.CURRENT_VERSION)
        ) {
            return
        }
        if (SessionHooks.isConnected) return
        if (!UpdateCheck.autoCheckDue(activity)) return
        UpdateCheck.markAutoChecked(activity)
        check(manual = false)
    }

    fun check(manual: Boolean) {
        if (manual) snack(UiStrings.text(R.string.update_checking), 2_000L)
        Bg.run("update-check") {
            val result = runCatching { UpdateCheck.fetchNewer(BuildConfig.VERSION_NAME) }
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                result
                    .onFailure {
                        log("UPDATE: check failed - ${it.message}")
                        if (manual) snack(UiStrings.text(R.string.update_check_failed), 2_000L)
                    }.onSuccess { update ->
                        when {
                            update == null -> {
                                log("UPDATE: ${BuildConfig.VERSION_NAME} is up to date")
                                if (manual) snack(UiStrings.text(R.string.update_none), 2_000L)
                            }
                            !manual && UpdateCheck.isIgnored(activity, update.version) ->
                                log("UPDATE: ${update.version} available, ignored by the user")
                            else -> {
                                log("UPDATE: ${update.version} available (installed ${BuildConfig.VERSION_NAME})")
                                showUpdateDialog(update)
                            }
                        }
                    }
            }
        }
    }

    private fun showUpdateDialog(update: UpdateCheck.Update) {
        val message =
            activity.getString(R.string.update_current, BuildConfig.VERSION_NAME) +
                if (update.notes.isBlank()) "" else "\n\n" + update.notes
        DarkMessageDialog.show(
            activity,
            activity.getString(R.string.update_title, update.version),
            message,
            listOf(
                DarkMessageDialog.Action(UiStrings.text(R.string.update_install), DarkMessageDialog.Emphasis.PRIMARY) {
                    startUpdate(update)
                },
                DarkMessageDialog.Action(UiStrings.text(R.string.update_not_today)) {
                    UpdateCheck.snoozeToday(activity)
                },
                DarkMessageDialog.Action(UiStrings.text(R.string.update_ignore)) {
                    UpdateCheck.ignore(activity, update.version)
                },
            ),
        )
    }

    private fun startUpdate(update: UpdateCheck.Update) {
        if (SessionHooks.isConnected) {
            snack(UiStrings.text(R.string.update_disconnect_first), 2_000L)
            return
        }
        if (!activity.packageManager.canRequestPackageInstalls()) {
            DarkMessageDialog.show(
                activity,
                UiStrings.text(R.string.update_allow_title),
                UiStrings.text(R.string.update_allow_body),
                listOf(
                    DarkMessageDialog.Action(UiStrings.text(R.string.update_allow_open), DarkMessageDialog.Emphasis.PRIMARY) {
                        runCatching {
                            activity.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:${activity.packageName}"),
                                ),
                            )
                        }
                    },
                    DarkMessageDialog.Action(UiStrings.text(R.string.aa_help_ok)) {},
                ),
            )
            return
        }
        val cancelled = AtomicBoolean(false)
        val bar =
            ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                isIndeterminate = true
                val pad = (16 * resources.displayMetrics.density).toInt()
                setPadding(0, pad / 2, 0, pad / 2)
            }
        val dialog =
            DarkMessageDialog.show(
                activity,
                activity.getString(R.string.update_downloading_title, update.version),
                UiStrings.text(R.string.update_downloading_body),
                listOf(DarkMessageDialog.Action(UiStrings.text(R.string.update_cancel)) { cancelled.set(true) }),
                cancelable = false,
                extra = bar,
            )
        log("UPDATE: downloading ${update.version}")
        Bg.run("update-download") {
            val result =
                runCatching {
                    val apk =
                        UpdateInstaller.download(activity, update, { cancelled.get() }) { pct ->
                            activity.runOnUiThread {
                                bar.isIndeterminate = pct < 0
                                if (pct >= 0) bar.progress = pct
                            }
                        }
                    UpdateInstaller.install(activity, apk)
                }
            activity.runOnUiThread {
                runCatching { dialog.dismiss() }
                result.onFailure {
                    if (it is UpdateInstaller.Cancelled) {
                        log("UPDATE: download cancelled")
                        return@onFailure
                    }
                    log("UPDATE: update failed - ${it.message}")
                    snack(UiStrings.text(R.string.update_failed_download), 4_000L)
                }
            }
        }
    }
}
