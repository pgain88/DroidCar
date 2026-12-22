package io.github.ezn24.droidcar.aa

import android.app.Activity
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.core.content.IntentCompat

/**
 * Started by Android when a head unit switches the phone into USB accessory mode as an Android Auto car
 * (res/xml/aa_accessory_filter.xml). Hands the accessory to [AndroidAutoController] and closes at once.
 */
class UsbAccessoryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val accessory =
            intent?.let { IntentCompat.getParcelableExtra(it, UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java) }
        if (accessory != null) {
            io.github.ezn24.droidcar.aa.transport.UsbProbeSniffer.recordAccessory(accessory)
            AndroidAutoController.onUsbAccessory(this, accessory)
        }
        finish()
    }
}
