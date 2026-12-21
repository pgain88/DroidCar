package io.github.ezn24.droidcar

import android.content.Context

/** Platform compatibility families. Non-Stellantis vehicle families have been removed. */
internal enum class CarFamily {
    OTHER,
    ;

    fun options(): List<HeadUnitProfile> = emptyList()

    companion object {
        fun ofIdentity(text: String?): CarFamily = OTHER

        fun of(
            maker: String?,
            model: String?,
        ): CarFamily = OTHER
    }
}

internal enum class CompatibilityFault { CONTROL, DECODER, AUDIO }

internal data class ProfileMemory(
    val good: HeadUnitProfile? = null,
    val pending: HeadUnitProfile? = null,
    val failed: Boolean = false,
    val previousFault: CompatibilityFault? = null,
) {
    fun candidate(
        family: CarFamily,
        native: HeadUnitProfile,
        fault: CompatibilityFault,
    ): HeadUnitProfile? = null

    fun outcome(
        family: CarFamily,
        native: HeadUnitProfile,
        attempt: HeadUnitProfile?,
        fault: CompatibilityFault?,
    ): ProfileMemory {
        if (fault == null) return ProfileMemory(good = attempt ?: HeadUnitProfile.GENERIC)
        if (attempt != null) {
            if (attempt == good && previousFault != fault) return copy(previousFault = fault)
            return copy(good = good?.takeUnless { it == attempt }, failed = true, previousFault = null, pending = null)
        }
        return this
    }
}

/** Per-car compatibility memory kept as a clean no-op for generic Ram / Stellantis head units. */
internal class CarCompatibility private constructor(
    private val context: Context,
    private val key: String,
    private val token: Long,
    val family: CarFamily,
    private val native: HeadUnitProfile,
    val attempt: HeadUnitProfile?,
    private val memory: ProfileMemory,
    private val log: (String) -> Unit,
) {
    @Volatile var attached = false

    @Volatile var control = false

    @Volatile var audioFault = false

    fun accepts(
        maker: String?,
        model: String?,
    ): Boolean = false

    fun observe(
        stable: Boolean,
        peerEnded: Boolean,
        hasVideo: Boolean,
        input: Boolean,
        syncRequests: Int,
        accepted: Boolean,
    ) = Unit

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("carplay_compatibility", Context.MODE_PRIVATE)

        private fun profile(value: String?) = HeadUnitProfile.entries.firstOrNull { it.name == value }

        fun observeChanges(
            context: Context,
            key: String,
            onChange: () -> Unit,
        ): () -> Unit = {}

        @Synchronized
        fun identify(
            context: Context,
            key: String,
            maker: String?,
            model: String?,
        ) = Unit

        fun family(
            context: Context,
            key: String,
            identity: String? = null,
        ): CarFamily = CarFamily.OTHER

        fun learnFamily(
            context: Context,
            key: String,
            identity: String?,
        ) = Unit

        fun manual(
            context: Context,
            key: String,
        ): HeadUnitProfile? = profile(prefs(context).getString("manual:$key", null))

        fun saved(
            context: Context,
            key: String,
        ): HeadUnitProfile? = profile(prefs(context).getString("good:$key", null))

        fun pending(
            context: Context,
            key: String,
        ): HeadUnitProfile? = profile(prefs(context).getString("next:$key", null))

        @Synchronized
        fun select(
            context: Context,
            key: String,
            choice: HeadUnitProfile?,
            reset: Boolean = false,
        ) = Unit

        @Synchronized
        fun forget(
            context: Context,
            key: String,
        ) {
            val p = prefs(context)
            val edit = p.edit()
            for (field in listOf("family", "identity", "manual", "good", "next", "fault", "blocked")) edit.remove("$field:$key")
            edit.putLong("token:$key", p.getLong("token:$key", 0) + 1).apply()
        }

        @Synchronized
        fun begin(
            context: Context,
            key: String,
            maker: String?,
            model: String?,
            workedBefore: Boolean,
            log: (String) -> Unit,
        ): CarCompatibility? = null
    }
}
