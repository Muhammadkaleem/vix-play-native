package com.devbytes.vixplayer.app.ui.premium

import com.devbytes.vixplayer.app.ui.common.DurationText
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText

/**
 * Central, adjustable reward model.
 *
 * Changing [REWARD_PER_AD_MS] re-prices *future* rewards without touching already-credited
 * entitlements — those are stored as absolute expiry timestamps, not as "N days", so a rate
 * change never retroactively shrinks or grows time a user has already earned.
 */
object RewardConfig {
    const val HOUR_MS = 3_600_000L

    /** Pro time credited per completed + verified rewarded ad. */
    const val REWARD_PER_AD_MS = 8L * HOUR_MS

    /**
     * Maximum Pro time that can be *banked* at once. Watching more ads never fails, but the
     * balance is capped here (a rolling cap, not a lifetime earning limit). Surfaced to the user
     * as "bank up to 48h". Adjustable without touching already-credited time.
     */
    const val MAX_BANK_MS = 48L * HOUR_MS

    /** Short "+8h" label for the Extend button. */
    val perAdShort: String get() = "+" + DurationText.hours(REWARD_PER_AD_MS / HOUR_MS)

    /** Short "48h" label for the bank cap. */
    val bankShort: String get() = DurationText.hours(MAX_BANK_MS / HOUR_MS)

    /** Human label for a duration (e.g. the per-ad reward shown before the ad starts). */
    fun label(ms: Long = REWARD_PER_AD_MS): String {
        val h = ms / HOUR_MS
        return when {
            h >= 24 && h % 24 == 0L -> AppText.plural(R.plurals.n_days, (h / 24).toInt())
            h >= 1 -> AppText.plural(R.plurals.n_hours, h.toInt())
            else -> AppText.get(R.string.min, ms / 60_000)
        }
    }

    /** Illustrative accumulation table for the rewards screen (completed ads → total Pro). */
    val tiers: List<Pair<Int, String>> get() = listOf(
        1 to AppText.plural(R.plurals.n_hours, 8),
        3 to AppText.plural(R.plurals.n_days, 1),
        6 to AppText.plural(R.plurals.n_days, 2),
        9 to AppText.plural(R.plurals.n_days, 3),
        15 to AppText.plural(R.plurals.n_days, 5),
        30 to AppText.plural(R.plurals.n_days, 10),
        90 to AppText.plural(R.plurals.n_days, 30),
    )
}
