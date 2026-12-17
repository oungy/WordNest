package io.github.oungy.wordnest.domain

import java.time.ZonedDateTime
import java.util.Locale

internal fun clockLabel(minutes: Int): String {
    require(minutes in 0..1439)
    return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)
}

internal fun nextReminder(now: ZonedDateTime, minutes: Int): ZonedDateTime {
    require(minutes in 0..1439)
    fun at(days: Long) = now.toLocalDate().plusDays(days)
        .atTime(minutes / 60, minutes % 60).atZone(now.zone)
    val today = at(0)
    return if (today.isAfter(now)) today else at(1)
}
