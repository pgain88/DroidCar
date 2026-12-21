package io.github.ezn24.droidcar

/**
 * Head unit profile used for generic protocol negotiation and wireless adapter detection.
 * Vehicle-specific workarounds for unrelated makes have been removed for Ram / Stellantis use.
 */
internal enum class HeadUnitProfile(
    val model: String? = null,
) {
    GENERIC,
    HEYINCAR,
    SMARTBOX,
    CARLINKIT,
    ;

    fun screenLatencyMs(alternate: Boolean): Long = 25L

    val label: String
        get() = model ?: name

    fun armsInput(): Boolean = true

    fun sendsAudio(): Boolean = true

    fun recordsWithFirstFrame(): Boolean = false

    fun tunnelLinkOnly(): Boolean = false

    fun recheckHotspot(): Boolean = false

    fun retryService(
        lastMiss: Long?,
        now: Long,
    ): Boolean = this == HEYINCAR && lastMiss != null && now - lastMiss >= 15_000L

    fun isModel(reported: Any?): Boolean {
        val own = model ?: return false
        val text = (reported as? CharSequence)?.toString()?.trim()?.removeSuffix("_") ?: return false
        return text.equals(own, ignoreCase = true)
    }

    companion object {
        private val hey = Regex("auto[\\s_-]*link|heyincar", RegexOption.IGNORE_CASE)
        private val smart = Regex("smart\\s*box", RegexOption.IGNORE_CASE)
        private val carlink = Regex("car\\s*link|auto\\s*kit|cpc200", RegexOption.IGNORE_CASE)

        fun adapter(name: String?): HeadUnitProfile =
            when {
                name == null -> GENERIC
                hey.containsMatchIn(name) -> HEYINCAR
                smart.containsMatchIn(name) -> SMARTBOX
                carlink.containsMatchIn(name) -> CARLINKIT
                else -> GENERIC
            }

        fun identify(
            maker: Any?,
            model: Any?,
        ): HeadUnitProfile = GENERIC

        fun ofIdentity(text: String?): HeadUnitProfile = GENERIC
    }
}
