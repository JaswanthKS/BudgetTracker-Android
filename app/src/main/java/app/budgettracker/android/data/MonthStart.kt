package app.budgettracker.android.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * The day a budget month starts on: 1 for normal calendar months, or a payday such as 25, which makes the
 * month run from the 25th to the 24th. Part of the person's settings; kept here so every total uses the same one.
 */
object MonthStart {
    const val MAX = 28 // every month has a 28th, so a month never starts on a missing day

    /** Observed by the screens, so totals follow a change at once. */
    var day by mutableIntStateOf(1)
        private set

    fun set(value: Int) { day = value.coerceIn(1, MAX) }
}

/** First day of the budget month that [d] falls in. */
fun monthStartOf(d: LocalDate, startDay: Int = MonthStart.day): LocalDate =
    if (d.dayOfMonth >= startDay) d.withDayOfMonth(startDay) else d.minusMonths(1).withDayOfMonth(startDay)

/** A budget month goes by the calendar month it starts in: with a start on the 25th, December runs Dec 25 to Jan 24. */
fun budgetMonthOf(d: LocalDate, startDay: Int = MonthStart.day): YearMonth = YearMonth.from(monthStartOf(d, startDay))

/** Where [today] is in its budget month. */
data class MonthSpan(val start: LocalDate, /** first day after it */ val end: LocalDate, val dayNumber: Int, val length: Int) {
    val daysLeft: Int get() = length - dayNumber + 1
}

fun monthSpan(today: LocalDate): MonthSpan {
    val s = monthStartOf(today)
    val e = s.plusMonths(1)
    return MonthSpan(s, e, ChronoUnit.DAYS.between(s, today).toInt() + 1, ChronoUnit.DAYS.between(s, e).toInt())
}
