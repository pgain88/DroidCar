package io.github.ezn24.droidcar.video

/**
 * Re-prime state for a receiver whose decoder was torn down (wireless adapter re-entry).
 */
internal class RePrimeGate(
    private val maxWaitMillis: Long = DEFAULT_MAX_WAIT_MS,
) {
    enum class Decision {
        SEND,
        DROP,
        SEND_WITH_CONFIG,
        SEND_WITH_CONFIG_TIMEOUT,
    }

    @Volatile
    private var requestedAt: Long = -1L

    val pending: Boolean get() = requestedAt >= 0

    fun request(nowMillis: Long) {
        if (requestedAt < 0) requestedAt = nowMillis
    }

    fun onFrame(
        keyFrame: Boolean,
        nowMillis: Long,
    ): Decision {
        val since = requestedAt
        if (since < 0) return Decision.SEND
        return when {
            keyFrame -> {
                requestedAt = -1L
                Decision.SEND_WITH_CONFIG
            }
            nowMillis - since >= maxWaitMillis -> {
                requestedAt = -1L
                Decision.SEND_WITH_CONFIG_TIMEOUT
            }
            else -> Decision.DROP
        }
    }

    companion object {
        const val DEFAULT_MAX_WAIT_MS = 1_500L
    }
}
