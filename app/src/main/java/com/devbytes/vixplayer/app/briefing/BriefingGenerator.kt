package com.devbytes.vixplayer.app.briefing

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds a [Brief] from the calendar with purely local heuristics — no summarization backend.
 * The "day shape" sentence and callouts (conflicts, long back-to-back stretches) are computed,
 * not LLM-generated, which is exactly why the calendar slice needs no external service.
 */
@Singleton
class BriefingGenerator @Inject constructor(
    private val calendar: CalendarSource,
) {
    suspend fun generate(zone: ZoneId): Brief {
        val all = calendar.eventsForToday(zone)
        val allDay = all.filter { it.isAllDay }
        val timed = all.filterNot { it.isAllDay }.sortedBy { it.start }
        val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).withZone(zone)

        val callouts = buildList {
            // Conflicts: overlapping timed events (cap at 3 lines).
            for (i in timed.indices) {
                for (j in i + 1 until timed.size) {
                    val a = timed[i]; val b = timed[j]
                    if (b.start < a.end && a.start < b.end) {
                        add(BriefCallout(AppText.get(R.string.conflict_and_overlap, a.title, b.title, fmt.format(maxOf(a.start, b.start)), fmt.format(minOf(a.end, b.end)))))
                    }
                }
            }
        }.take(3) + longestBackToBackCallout(timed, fmt)

        return Brief(
            daySummary = daySummary(timed, allDay, callouts.isNotEmpty(), fmt),
            callouts = callouts,
            timedEvents = timed,
            allDayEvents = allDay,
        )
    }

    /** Flags a continuous stretch of meetings (gaps < 15 min) longer than 3 hours. */
    private fun longestBackToBackCallout(timed: List<BriefEvent>, fmt: DateTimeFormatter): List<BriefCallout> {
        if (timed.size < 2) return emptyList()
        var runStart = timed.first().start
        var runEnd = timed.first().end
        var best: Pair<java.time.Instant, java.time.Instant>? = null
        for (e in timed.drop(1)) {
            if (Duration.between(runEnd, e.start).toMinutes() <= 15) {
                if (e.end > runEnd) runEnd = e.end
            } else {
                if (Duration.between(runStart, runEnd).toHours() >= 3) best = runStart to runEnd
                runStart = e.start; runEnd = e.end
            }
        }
        if (Duration.between(runStart, runEnd).toHours() >= 3) best = runStart to runEnd
        return best?.let { listOf(BriefCallout(AppText.get(R.string.back_to_back_from_to_plan_a_break, fmt.format(it.first), fmt.format(it.second)))) } ?: emptyList()
    }

    private fun daySummary(
        timed: List<BriefEvent>,
        allDay: List<BriefEvent>,
        hasConflict: Boolean,
        fmt: DateTimeFormatter,
    ): String {
        if (timed.isEmpty() && allDay.isEmpty()) return AppText.get(R.string.all_clear_today_nothing_on_your_calendar)
        if (timed.isEmpty()) return AppText.plural(R.plurals.no_timed_meetings_n_all_day_items, allDay.size)
        val count = timed.size
        val first = fmt.format(timed.first().start)
        val base = AppText.plural(R.plurals.n_meetings_today_first_at, count, count, first)
        return if (hasConflict) AppText.get(R.string.one_conflict_to_sort_out, base) else base
    }

}
