package io.github.ezn24.droidcar.aa.transport

import aap_protobuf.service.control.message.ServiceDiscoveryResponseOuterClass.ServiceDiscoveryResponse
import android.content.Context
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.prototux.aare.aap.Transport
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Wired USB & Android Auto handshake sniffer / probe.
 *
 * Lets you plug into a newer head unit and inspect:
 * 1. Raw USB accessory (AOA) & USB host-mode device descriptors via [UsbManager] (no Shizuku or extra permissions).
 * 2. Passive AAP frame headers (`HU→PH` / `PH→HU`, channel, flags, size, and plaintext msg ID) without altering traffic
 *    or logging keys/payload contents.
 * 3. Handshake outcome (cert offered, Google-issued flag, refusal status code) and every advertised service/channel
 *    from [ServiceDiscoveryResponse].
 */
object UsbProbeSniffer {
    data class AccessoryInfo(
        val manufacturer: String,
        val model: String,
        val description: String,
        val version: String,
        val uri: String,
        val serial: String,
        val matchesAaFilter: Boolean,
        val capturedAtMs: Long = System.currentTimeMillis(),
    )

    data class UsbDeviceInfo(
        val deviceName: String,
        val vendorIdHex: String,
        val productIdHex: String,
        val manufacturer: String,
        val product: String,
        val deviceClass: Int,
        val deviceSubclass: Int,
        val deviceProtocol: Int,
        val interfaceCount: Int,
        val interfaceSummary: String,
    )

    data class ChannelInfo(
        val id: Int,
        val kind: String,
        val detail: String,
    )

    data class FrameEntry(
        val timeMs: Long,
        val direction: String,
        val channel: Int,
        val flags: Int,
        val payloadLen: Int,
        val msgIdHex: String?,
        val encrypted: Boolean,
    ) {
        fun format(): String {
            val ts = TIME_FMT.format(Date(timeMs))
            val enc = if (encrypted) "ENC" else "CLR"
            val msg = msgIdHex?.let { " msg=0x$it" } ?: ""
            return "$ts $direction ch=$channel $enc flags=0x${flags.toString(16)} len=$payloadLen$msg"
        }
    }

    data class ProbeSnapshot(
        val lastScanMs: Long = 0L,
        val accessories: List<AccessoryInfo> = emptyList(),
        val devices: List<UsbDeviceInfo> = emptyList(),
        val activeTransport: String = "Idle",
        val handshakeStage: String = "Not started",
        val certOffered: String = "",
        val certGoogleIssued: Boolean = false,
        val certRefusal: String = "",
        val headUnitSummary: String = "",
        val channels: List<ChannelInfo> = emptyList(),
        val frames: List<FrameEntry> = emptyList(),
        val notes: List<String> = emptyList(),
        val totalFramesRx: Long = 0L,
        val totalFramesTx: Long = 0L,
        val totalBytesRx: Long = 0L,
        val totalBytesTx: Long = 0L,
    )

    private const val MAX_FRAMES = 120
    private const val MAX_NOTES = 40
    private val TIME_FMT = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val lock = Any()
    private val _state = MutableStateFlow(ProbeSnapshot())
    val state: StateFlow<ProbeSnapshot> = _state.asStateFlow()

    /** Scans currently attached USB accessories and USB host-mode devices via Android's [UsbManager]. */
    fun scanUsb(context: Context): ProbeSnapshot {
        val usb = context.getSystemService(UsbManager::class.java)
        val accessories =
            runCatching { usb?.accessoryList.orEmpty() }
                .getOrDefault(emptyArray())
                .map { it.toInfo() }
        val devices =
            runCatching { usb?.deviceList?.values.orEmpty() }
                .getOrDefault(emptyList())
                .map { dev ->
                    val ifaces =
                        (0 until dev.interfaceCount).joinToString(", ") { i ->
                            val inf = dev.getInterface(i)
                            "cls=${inf.interfaceClass}/${inf.interfaceSubclass}/${inf.interfaceProtocol} ep=${inf.endpointCount}"
                        }
                    UsbDeviceInfo(
                        deviceName = dev.deviceName,
                        vendorIdHex = "%04x".format(dev.vendorId),
                        productIdHex = "%04x".format(dev.productId),
                        manufacturer = runCatching { dev.manufacturerName }.getOrNull().orEmpty(),
                        product = runCatching { dev.productName }.getOrNull().orEmpty(),
                        deviceClass = dev.deviceClass,
                        deviceSubclass = dev.deviceSubclass,
                        deviceProtocol = dev.deviceProtocol,
                        interfaceCount = dev.interfaceCount,
                        interfaceSummary = ifaces.ifEmpty { "none" },
                    )
                }
        val note =
            when {
                accessories.isNotEmpty() -> {
                    val aaCount = accessories.count { it.matchesAaFilter }
                    "USB scan: ${accessories.size} accessory ($aaCount match AA filter)"
                }
                devices.isNotEmpty() -> "USB scan: ${devices.size} host-mode device(s) attached (no AOA accessory yet)"
                else -> "USB scan: no accessory or USB device visible"
            }
        return update {
            it.copy(
                lastScanMs = System.currentTimeMillis(),
                accessories = accessories,
                devices = devices,
                notes = (listOf(note) + it.notes).take(MAX_NOTES),
            )
        }
    }

    /** Records any attached USB accessory — even if it does not match the AA filter strings. */
    fun recordAccessory(accessory: UsbAccessory) {
        val info = accessory.toInfo()
        val msg =
            if (info.matchesAaFilter) {
                "AOA attached: '${info.manufacturer}' / '${info.model}' v${info.version} (AA match)"
            } else {
                "AOA attached (non-AA strings!): mfr='${info.manufacturer}' model='${info.model}' v${info.version} desc='${info.description}'"
            }
        update { cur ->
            val merged = (listOf(info) + cur.accessories.filterNot { it.model == info.model && it.manufacturer == info.manufacturer && it.serial == info.serial }).take(8)
            cur.copy(
                lastScanMs = System.currentTimeMillis(),
                accessories = merged,
                notes = (listOf(msg) + cur.notes).take(MAX_NOTES),
            )
        }
    }

    fun startSession(
        via: String,
        certName: String,
        isGoogleIssued: Boolean,
        probeOnly: Boolean,
    ) {
        val mode = if (probeOnly) "probe-only" else "normal"
        update { cur ->
            cur.copy(
                activeTransport = "$via ($mode)",
                handshakeStage = "Starting TLS / version exchange",
                certOffered = certName,
                certGoogleIssued = isGoogleIssued,
                certRefusal = "",
                headUnitSummary = "",
                channels = emptyList(),
                frames = emptyList(),
                totalFramesRx = 0L,
                totalFramesTx = 0L,
                totalBytesRx = 0L,
                totalBytesTx = 0L,
                notes = (listOf("Session started: $via ($mode), cert='$certName' google=$isGoogleIssued") + cur.notes).take(MAX_NOTES),
            )
        }
    }

    fun recordStage(stage: String, note: String? = null) {
        update { cur ->
            cur.copy(
                handshakeStage = stage,
                notes = if (note != null) (listOf(note) + cur.notes).take(MAX_NOTES) else cur.notes,
            )
        }
    }

    fun recordCertRefusal(detail: String) {
        update { cur ->
            cur.copy(
                certRefusal = detail,
                handshakeStage = "Certificate refused",
                notes = (listOf("CERT REFUSED: $detail") + cur.notes).take(MAX_NOTES),
            )
        }
    }

    fun recordServiceDiscovery(resp: ServiceDiscoveryResponse) {
        val hu = resp.headunitInfo
        val make = hu.make.ifEmpty { resp.make }.trim()
        val model = hu.model.ifEmpty { resp.model }.trim()
        val year = hu.year.ifEmpty { resp.year }.trim()
        val sw = hu.headUnitSoftwareBuild.ifEmpty { resp.headUnitSoftwareBuild }.trim()
        val driverPos = resp.driverPosition.name
        val summary =
            buildString {
                append(resp.displayName.ifBlank { "$make $model".trim() }.ifBlank { "Unknown HU" })
                if (make.isNotBlank() || model.isNotBlank()) append(" [$make $model $year]".replace("  ", " "))
                if (sw.isNotBlank()) append(" sw=$sw")
                append(" • $driverPos • ${resp.channelsCount} channels • cfg=0x${resp.sessionConfiguration.toString(16)}")
            }
        val parsed =
            resp.channelsList.map { s ->
                val (kind, detail) =
                    when {
                        s.hasMediaSinkService() && s.mediaSinkService.videoConfigsCount > 0 -> {
                            val sink = s.mediaSinkService
                            val cfgs =
                                sink.videoConfigsList.joinToString("; ") {
                                    "${it.codecResolution.name}@${it.frameRate.name} dpi=${it.density} margin=${it.widthMargin}x${it.heightMargin}"
                                }
                            "VIDEO" to "displayType=${sink.displayType.number} codec=${sink.availableType.name} [$cfgs]"
                        }
                        s.hasMediaSinkService() -> {
                            val sink = s.mediaSinkService
                            val cfgs =
                                sink.audioConfigsList.joinToString("; ") {
                                    "${it.samplingRate}Hz/${it.numberOfChannels}ch/${it.numberOfBits}b"
                                }
                            "AUDIO_SINK" to "type=${sink.audioType.name} codec=${sink.availableType.name} [$cfgs]"
                        }
                        s.hasMediaSourceService() -> {
                            val src = s.mediaSourceService
                            val cfg = src.audioConfig
                            "MIC_SOURCE" to "codec=${src.availableType.name} ${cfg.samplingRate}Hz/${cfg.numberOfChannels}ch/${cfg.numberOfBits}b"
                        }
                        s.hasInputSourceService() -> {
                            val inp = s.inputSourceService
                            val touch = inp.touchscreenList.joinToString { "${it.width}x${it.height} (${it.type.name})" }
                            val keys = inp.keycodesSupportedCount
                            "INPUT" to "keys=$keys touch=[$touch] touchpad=${inp.touchpadCount}"
                        }
                        s.hasSensorSourceService() -> {
                            val names = s.sensorSourceService.sensorsList.joinToString { it.sensorType.name.removePrefix("SENSOR_") }
                            "SENSORS" to names
                        }
                        s.hasNavigationStatusService() -> {
                            val nav = s.navigationStatusService
                            val img =
                                if (nav.hasImageOptions()) {
                                    val o = nav.imageOptions
                                    "${o.width}x${o.height}/${o.colourDepthBits}b"
                                } else {
                                    "vector/text"
                                }
                            "NAV_STATUS" to "minInterval=${nav.minimumIntervalMs}ms img=$img type=${nav.type.name}"
                        }
                        s.hasBluetoothService() -> {
                            val bt = s.bluetoothService
                            "BLUETOOTH" to "addr=${bt.carAddress.take(8)}… methods=${bt.supportedPairingMethodsCount}"
                        }
                        s.hasWifiProjectionService() -> {
                            val wf = s.wifiProjectionService
                            "WIFI_PROJ" to "bssid=${wf.carWifiBssid.take(8)}…"
                        }
                        s.hasVendorExtensionService() -> {
                            "VENDOR_EXT" to s.vendorExtensionService.name
                        }
                        s.hasRadioService() -> "RADIO" to "id=${s.id}"
                        s.hasPhoneStatusService() -> "PHONE_STATUS" to "id=${s.id}"
                        s.hasMediaPlaybackService() -> "MEDIA_PLAYBACK" to "id=${s.id}"
                        s.hasMediaBrowserService() -> "MEDIA_BROWSER" to "id=${s.id}"
                        s.hasGenericNotificationService() -> "NOTIFICATIONS" to "id=${s.id}"
                        s.hasCarControlService() -> "CAR_CONTROL" to "id=${s.id}"
                        s.hasCarLocalMediaService() -> "CAR_LOCAL_MEDIA" to "id=${s.id}"
                        s.hasBufferedMediaService() -> "BUFFERED_MEDIA" to "id=${s.id}"
                        s.hasCarIntentService() -> "CAR_INTENT" to "id=${s.id}"
                        else -> "OTHER" to "service id=${s.id}"
                    }
                ChannelInfo(s.id, kind, detail)
            }
        update { cur ->
            cur.copy(
                handshakeStage = "Service discovery received (${parsed.size} channels)",
                headUnitSummary = summary,
                channels = parsed,
                notes = (listOf("DISCOVERY: $summary") + cur.notes).take(MAX_NOTES),
            )
        }
    }

    fun recordSessionClosed(reason: String) {
        update { cur ->
            cur.copy(
                activeTransport = "Idle",
                handshakeStage = "Closed: $reason",
                notes = (listOf("Session closed: $reason") + cur.notes).take(MAX_NOTES),
            )
        }
    }

    fun clear() {
        synchronized(lock) {
            _state.value = ProbeSnapshot()
        }
    }

    fun wrap(delegate: Transport): Transport = SniffingTransport(delegate)

    fun formatReport(): String {
        val s = _state.value
        return buildString {
            appendLine("=== DroidCar Wired USB / AA Probe Report ===")
            appendLine("Transport: ${s.activeTransport}")
            appendLine("Stage: ${s.handshakeStage}")
            if (s.certOffered.isNotBlank()) {
                appendLine("Cert offered: ${s.certOffered} (Google-issued=${s.certGoogleIssued})")
            }
            if (s.certRefusal.isNotBlank()) {
                appendLine("Cert refusal: ${s.certRefusal}")
            }
            appendLine("Traffic: RX ${s.totalFramesRx} frames (${s.totalBytesRx}B) / TX ${s.totalFramesTx} frames (${s.totalBytesTx}B)")
            if (s.headUnitSummary.isNotBlank()) {
                appendLine()
                appendLine("Head Unit: ${s.headUnitSummary}")
            }
            if (s.accessories.isNotEmpty()) {
                appendLine()
                appendLine("USB Accessories (${s.accessories.size}):")
                s.accessories.forEach {
                    appendLine("  - mfr='${it.manufacturer}' model='${it.model}' ver='${it.version}' desc='${it.description}' aaMatch=${it.matchesAaFilter}")
                }
            }
            if (s.devices.isNotEmpty()) {
                appendLine()
                appendLine("USB Devices (${s.devices.size}):")
                s.devices.forEach {
                    appendLine("  - ${it.vendorIdHex}:${it.productIdHex} '${it.manufacturer} ${it.product}' cls=${it.deviceClass}/${it.deviceSubclass}/${it.deviceProtocol} ifaces=[${it.interfaceSummary}]")
                }
            }
            if (s.channels.isNotEmpty()) {
                appendLine()
                appendLine("Advertised Channels (${s.channels.size}):")
                s.channels.forEach { appendLine("  - ch=${it.id} [${it.kind}] ${it.detail}") }
            }
            if (s.notes.isNotEmpty()) {
                appendLine()
                appendLine("Events:")
                s.notes.take(20).forEach { appendLine("  * $it") }
            }
            if (s.frames.isNotEmpty()) {
                appendLine()
                appendLine("Recent Frames (${s.frames.size}):")
                s.frames.takeLast(40).forEach { appendLine("  ${it.format()}") }
            }
        }
    }

    private fun recordFrame(
        direction: String,
        channel: Int,
        flags: Int,
        payloadLen: Int,
        msgIdHex: String?,
        encrypted: Boolean,
    ) {
        val entry = FrameEntry(System.currentTimeMillis(), direction, channel, flags, payloadLen, msgIdHex, encrypted)
        update { cur ->
            val updatedFrames = (cur.frames + entry).let { if (it.size > MAX_FRAMES) it.takeLast(MAX_FRAMES) else it }
            if (direction == "HU→PH") {
                cur.copy(
                    frames = updatedFrames,
                    totalFramesRx = cur.totalFramesRx + 1,
                    totalBytesRx = cur.totalBytesRx + payloadLen,
                )
            } else {
                cur.copy(
                    frames = updatedFrames,
                    totalFramesTx = cur.totalFramesTx + 1,
                    totalBytesTx = cur.totalBytesTx + payloadLen,
                )
            }
        }
    }

    private fun update(block: (ProbeSnapshot) -> ProbeSnapshot): ProbeSnapshot {
        synchronized(lock) {
            return block(_state.value).also { _state.value = it }
        }
    }

    private fun UsbAccessory.toInfo(): AccessoryInfo =
        AccessoryInfo(
            manufacturer = manufacturer.orEmpty(),
            model = model.orEmpty(),
            description = description.orEmpty(),
            version = version.orEmpty(),
            uri = uri.orEmpty(),
            serial = serial.orEmpty(),
            matchesAaFilter = UsbAccessoryTransport.isAndroidAuto(this),
        )

    /**
     * Pass-through transport that observes AAP frame headers without modifying any bytes.
     * Frame layout: [channel:1][flags:1][length:2 BE] (or 8-byte extended when FIRST without LAST),
     * followed by payload; unencrypted frames start with a 2-byte big-endian message ID.
     */
    private class SniffingTransport(
        private val delegate: Transport,
    ) : Transport {
        override val name: String get() = delegate.name

        private val rxSniffer = FrameHeaderParser("HU→PH")
        private val txSniffer = FrameHeaderParser("PH→HU")

        override val input: InputStream =
            object : FilterInputStream(delegate.input) {
                override fun read(): Int {
                    val b = super.read()
                    if (b >= 0) rxSniffer.feedByte(b)
                    return b
                }

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = super.read(b, off, len)
                    if (n > 0) rxSniffer.feed(b, off, n)
                    return n
                }
            }

        override val output: OutputStream =
            object : FilterOutputStream(delegate.output) {
                override fun write(b: Int) {
                    txSniffer.feedByte(b)
                    super.write(b)
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (len > 0) txSniffer.feed(b, off, len)
                    out.write(b, off, len)
                }

                override fun flush() {
                    out.flush()
                }
            }

        override fun close() = delegate.close()
    }

    /** Tiny streaming parser for AAP frame boundaries; ignores malformed/desynced data safely. */
    private class FrameHeaderParser(
        private val direction: String,
    ) {
        private var state = 0 // 0=header, 1=extLen, 2=skipPayload
        private val hdr = ByteArray(4)
        private var hdrPos = 0
        private var extPos = 0
        private var ch = 0
        private var flags = 0
        private var remaining = 0
        private var payloadLen = 0
        private var msgHi = -1
        private var msgLo = -1
        private var encrypted = false
        private var emitted = false

        fun feedByte(v: Int) {
            val b = v and 0xFF
            when (state) {
                0 -> {
                    hdr[hdrPos++] = b.toByte()
                    if (hdrPos == 4) {
                        hdrPos = 0
                        ch = hdr[0].toInt() and 0xFF
                        flags = hdr[1].toInt() and 0xFF
                        payloadLen = ((hdr[2].toInt() and 0xFF) shl 8) or (hdr[3].toInt() and 0xFF)
                        encrypted = (flags and 0x08) != 0
                        val firstNotLast = (flags and 0x01) != 0 && (flags and 0x02) == 0
                        msgHi = -1
                        msgLo = -1
                        emitted = false
                        if (firstNotLast) {
                            extPos = 0
                            state = 1
                        } else {
                            remaining = payloadLen
                            if (remaining == 0) {
                                recordFrame(direction, ch, flags, 0, null, encrypted)
                                emitted = true
                                state = 0
                            } else {
                                state = 2
                            }
                        }
                    }
                }
                1 -> {
                    extPos++
                    if (extPos == 4) {
                        remaining = payloadLen
                        state = if (remaining > 0) 2 else 0
                    }
                }
                2 -> {
                    if (!encrypted) {
                        if (msgHi < 0) {
                            msgHi = b
                        } else if (msgLo < 0) {
                            msgLo = b
                            val msgHex = "%04x".format((msgHi shl 8) or msgLo)
                            recordFrame(direction, ch, flags, payloadLen, msgHex, false)
                            emitted = true
                        }
                    } else if (!emitted) {
                        recordFrame(direction, ch, flags, payloadLen, null, true)
                        emitted = true
                    }
                    remaining--
                    if (remaining <= 0) {
                        if (!emitted) {
                            recordFrame(direction, ch, flags, payloadLen, null, encrypted)
                        }
                        state = 0
                    }
                }
            }
        }

        fun feed(buf: ByteArray, off: Int, len: Int) {
            val end = off + len
            var i = off
            while (i < end) {
                feedByte(buf[i].toInt())
                i++
            }
        }
    }
}
