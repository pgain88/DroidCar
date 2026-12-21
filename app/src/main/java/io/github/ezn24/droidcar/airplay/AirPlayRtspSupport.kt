package io.github.ezn24.droidcar.airplay

import java.net.Inet6Address

/** Streaming RTSP message framing, header parsing, and MAC/UUID utilities for [AirPlayClient]. */
internal object AirPlayRtspSupport {
    val HEAD_SEPARATOR = "\r\n\r\n".toByteArray(Charsets.US_ASCII)
    val CSEQ_REGEX = Regex("CSeq:\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val CONTENT_LENGTH_REGEX = Regex("Content-Length:\\s*(\\d+)", RegexOption.IGNORE_CASE)

    fun parseRtspHead(headText: String): Pair<String, Int> {
        val firstLine = headText.lineSequence().firstOrNull().orEmpty()
        val contentLength =
            CONTENT_LENGTH_REGEX
                .find(headText)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
                ?: 0
        return firstLine to contentLength
    }

    fun indexOf(
        haystack: ByteArray,
        needle: ByteArray,
    ): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        for (index in 0..haystack.size - needle.size) {
            var match = true
            for (offset in needle.indices) {
                if (haystack[index + offset] != needle[offset]) {
                    match = false
                    break
                }
            }
            if (match) return index
        }
        return -1
    }

    fun parseRtspMessage(buffer: ByteArray): ParsedRtsp? {
        val separatorIndex = indexOf(buffer, HEAD_SEPARATOR)
        if (separatorIndex < 0) return null
        val headText = String(buffer, 0, separatorIndex, Charsets.ISO_8859_1)
        val (statusLine, contentLength) = parseRtspHead(headText)
        val bodyStart = separatorIndex + HEAD_SEPARATOR.size
        if (buffer.size - bodyStart < contentLength) return null
        val responseBody = buffer.copyOfRange(bodyStart, bodyStart + contentLength)
        val rest =
            if (buffer.size > bodyStart + contentLength) {
                buffer.copyOfRange(bodyStart + contentLength, buffer.size)
            } else {
                ByteArray(0)
            }
        return ParsedRtsp(statusLine, responseBody, headText, rest)
    }

    fun typeName(value: Any?): String =
        when (value) {
            null -> "null"
            is ByteArray -> "data(${value.size}B)"
            is List<*> -> "list(${value.size})"
            is Map<*, *> -> "dict(${value.size})"
            is String -> "str(${value.length})"
            else -> value.javaClass.simpleName
        }

    fun uuidText(value: Any?): String? =
        when (value) {
            null -> null
            is String -> value.takeIf { it.isNotBlank() }
            is ByteArray ->
                if (value.size == 16) {
                    val hex = value.joinToString("") { "%02x".format(it) }
                    "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
                        "${hex.substring(16, 20)}-${hex.substring(20)}"
                } else {
                    value.joinToString("") { "%02x".format(it) }
                }
            is Number -> value.toString()
            else -> value.toString().takeIf { it.isNotBlank() }
        }

    fun hexToBytes(hex: String): ByteArray? {
        val cleaned = hex.trim()
        if (cleaned.length % 2 != 0) return null
        return try {
            ByteArray(cleaned.length / 2) { index ->
                cleaned.substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}

/** Streaming RTSP message reassembler: feed arbitrary plaintext fragments, pop complete messages (first line + body). */
internal class RtspAccumulator {
    class Message(
        val firstLine: String,
        val head: String,
        val body: ByteArray,
    )

    private var buffer = ByteArray(0)

    fun offer(bytes: ByteArray): List<Message> {
        if (bytes.isEmpty()) return emptyList()
        buffer += bytes
        val messages = ArrayList<Message>()
        while (true) {
            val index = AirPlayRtspSupport.indexOf(buffer, AirPlayRtspSupport.HEAD_SEPARATOR)
            if (index < 0) break
            val headText = String(buffer, 0, index, Charsets.ISO_8859_1)
            val (firstLine, contentLength) = AirPlayRtspSupport.parseRtspHead(headText)
            val bodyStart = index + AirPlayRtspSupport.HEAD_SEPARATOR.size
            if (buffer.size - bodyStart < contentLength) break
            messages +=
                Message(
                    firstLine,
                    headText,
                    buffer.copyOfRange(bodyStart, bodyStart + contentLength),
                )
            buffer = buffer.copyOfRange(bodyStart + contentLength, buffer.size)
        }
        return messages
    }
}

/** Control channel message (for CSeq dispatch; head is for diagnostics and request/reply classification). */
internal class RtspMessage(
    val statusLine: String,
    val body: ByteArray,
    val head: String,
) {
    val cseq: Int? =
        AirPlayRtspSupport.CSEQ_REGEX
            .find(head)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()

    val isRequest: Boolean =
        statusLine.split(" ").let { tokens -> tokens.size >= 2 && tokens[1].startsWith("/") }
}

/** Parse result (message + unconsumed remaining bytes). */
internal class ParsedRtsp(
    val statusLine: String,
    val body: ByteArray,
    val head: String,
    val rest: ByteArray,
)

/**
 * Pairing failure retry backoff (pure function, pinned by replay tests): 403 = "trust established, head unit not ready".
 */
internal fun pairingRetryBackoffMs(failureMessage: String): Long = if (failureMessage.contains("403")) 5_000L else 500L

/** `disableBluetooth` command body: deviceID is "MAC address of Bluetooth device to disable connectivity to" (Apple). */
internal fun disableBluetoothCommand(bluetoothMac: String): Map<String, Any?> =
    linkedMapOf(
        "type" to "disableBluetooth",
        "params" to linkedMapOf<String, Any?>("deviceID" to bluetoothMac.uppercase()),
    )

private val MAC_ADDRESS_REGEX = Regex("([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}")

/** The MAC an EUI-64 link-local address was formed from; null for privacy or random link-locals. */
internal fun macFromLinkLocal(address: Inet6Address): String? {
    val b = address.address
    if (b.size != 16 || b[0] != 0xFE.toByte() || (b[1].toInt() and 0xC0) != 0x80) return null
    if (b[11] != 0xFF.toByte() || b[12] != 0xFE.toByte()) return null
    val mac = byteArrayOf((b[8].toInt() xor 0x02).toByte(), b[9], b[10], b[13], b[14], b[15])
    return normalizeMacAddress(mac.joinToString(":") { "%02X".format(it) })
}

internal fun normalizeMacAddress(text: String?): String? {
    val found = text?.let { MAC_ADDRESS_REGEX.find(it)?.value } ?: return null
    val mac = found.replace('-', ':').uppercase()
    return mac.takeIf { it != "02:00:00:00:00:00" && it != "00:00:00:00:00:00" }
}
