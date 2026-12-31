package br.com.readingmax.domain

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class Forecast(val low: Int, val center: Int, val high: Int, val previous: Int?, val measured: Boolean)
data class Goal(val minutes: Int, val units: Int?, val completion: LocalDate?, val rate: Double?)
data class Adjustment(val missed: Int, val extras: List<Int>)

private fun Plan.capacity(start: LocalDate, days: Int): Int =
    (0 until days).sumOf { minutesOn(start.plusDays(it.toLong())) }

internal fun Volume.rate(today: LocalDate): Double? {
    val recent = sessions.filter { it.day in today.toEpochDay() - 29..today.toEpochDay() && it.delta > 0 }
    val seconds = recent.sumOf { it.seconds.toLong() }
    if (seconds == 0L) return null
    return recent.sumOf { it.delta.toLong() } * 60.0 / seconds
}

/** The regular routine, excluding days off and temporary catch-up minutes. */
fun Plan.pagesPerDay(volume: Volume, today: LocalDate): IntRange? {
    if (volume.book.format != Format.PRINT) return null
    val speed = volume.rate(today) ?: return null
    val days = minutes.filter { it > 0 }
    if (days.isEmpty()) return null
    return floor(speed * days.min()).toInt()..floor(speed * days.max()).toInt()
}

internal fun Reading.beginForPlan(): Reading = when (status) {
    ReadingStatus.FINISHED -> Reading(bookId = bookId, status = ReadingStatus.READING)
    else -> copy(status = ReadingStatus.READING)
}

/** Project the same change as setPlan without altering the saved shelf or previous plan versions. */
fun Library.previewPlan(draft: Plan, start: Reading? = null): Library {
    val next = start?.beginForPlan()
    val projected = when {
        next == null -> readings
        next.id != start.id -> listOf(next) + readings
        else -> readings.map { if (it.id == next.id) next else it }
    }
    return copy(plans = listOf(draft) + plans, readings = projected)
}

fun Plan.goal(volume: Volume, today: LocalDate, secondsToday: Long): Goal {
    val minutesLeft = maxOf(0, minutesOn(today) - (secondsToday / 60).toInt())
    val rate = volume.rate(today) ?: return Goal(minutesLeft, null, null, null)
    val remaining = volume.remaining
    val units = floor(minutesLeft * rate).toInt().coerceAtMost(remaining ?: Int.MAX_VALUE)
    var time = remaining?.div(rate) ?: return Goal(minutesLeft, units, null, rate)
    time -= minutesLeft
    if (time <= 0) return Goal(minutesLeft, units, today, rate)
    val weekly = minutes.sum()
    if (weekly == 0) return Goal(minutesLeft, units, null, rate)
    var day = today
    while (day.toEpochDay() < since + 6) {
        day = day.plusDays(1)
        time -= minutesOn(day)
        if (time <= 0.000001) return Goal(minutesLeft, units, day, rate)
    }
    val wholeWeeks = ceil(time / weekly).toLong() - 1
    time -= wholeWeeks * weekly
    day = day.plusWeeks(wholeWeeks)
    repeat(7) {
        day = day.plusDays(1)
        time -= minutesOn(day)
        if (time <= 0.000001) return Goal(minutesLeft, units, day, rate)
    }
    return Goal(minutesLeft, units, day, rate)
}

fun Library.adjustment(today: LocalDate): Adjustment? {
    val activePlan = plan ?: return null
    val missed = (1L..7L).map { today.minusDays(it) }.filter { it.toEpochDay() >= activePlan.since }
        .sumOf { maxOf(0, activePlan.minutesOn(it) - (secondsOn(it) / 60).toInt()) }
    if (missed == 0) return null
    val week = (0L..6L).map { activePlan.minutesOn(today.plusDays(it)) }
    var remainingDays = week.count { it > 0 }
    if (remainingDays == 0) return null
    var left = missed
    val extras = week.mapIndexed { offset, minutes ->
        if (minutes == 0) return@mapIndexed 0
        val share = ceil(left.toDouble() / remainingDays).toInt().coerceAtMost(1440 - minutes)
        remainingDays--
        left -= share
        minutes - activePlan.minutes[today.plusDays(offset.toLong()).dayOfWeek.value - 1] + share
    }
    return if (left == 0) Adjustment(missed, extras) else null
}

fun Library.referenceHistory(today: LocalDate): Int? {
    val plan = plan ?: return null
    val pastYear = today.minusYears(1).toEpochDay()
    if (plan.baselineDay > pastYear) return plan.previousBooks
    val days = (pastYear + 1)..today.toEpochDay()
    return readings.count { it.finishedOn in days }
}

fun Library.forecast(today: LocalDate): Forecast? {
    val plan = plan ?: return null
    val todayIndex = today.toEpochDay()
    val history = referenceHistory(today)
    val available = plan.capacity(today, 365)
    if (available == 0) return Forecast(0, 0, 0, history, false)
    val totals = sessions.groupBy { it.readingId }
    val complete = readings.filter { it.finishedOn != null && it.initial == 0 }.mapNotNull { reading ->
        val logs = totals[reading.id] ?: return@mapNotNull null
        if (logs.last().start != 0 || logs.first().end != byBook.getValue(reading.bookId).limit ||
            logs.zipWithNext().any { (newer, older) -> newer.start != older.end }) {
            return@mapNotNull null
        }
        logs.sumOf { it.seconds.toLong() } / 60.0
    }
    val calibrated = current.mapNotNull { volume ->
        val rate = volume.rate(today) ?: return@mapNotNull null
        volume.book.limit?.div(rate)
    }
    val durations = complete.ifEmpty { calibrated }
    if (durations.isEmpty()) return null

    val previousDays = (1L..30L).map { today.minusDays(it) }
        .map { day -> day to (planOn(day)?.minutesOn(day) ?: 0) }
        .filter { it.second > 0 }
    val adherence = if (previousDays.size < 5) 1.0 else {
        val logged = previousDays.sumOf { secondsOn(it.first) }
        (logged / (previousDays.sumOf { it.second } * 60.0)).coerceAtMost(1.0)
    }
    val observed = (todayIndex - plans.minOf { it.since }).coerceIn(0L, 90L)
    val weight = if (history == null) 0.0 else 0.4 * (1.0 - observed / 90.0)
    fun estimate(attendance: Double, duration: Double): Double =
        available * attendance / duration * (1 - weight) + (history ?: 0) * weight

    val average = durations.average()
    val center = estimate(adherence, average)
    val low = estimate(adherence * 0.85, average * 1.1)
    val high = estimate((adherence * 1.15).coerceAtMost(1.0), average * 0.9)
    return Forecast(floor(low).toInt(), center.roundToInt(), ceil(high).toInt(), history, complete.isNotEmpty())
}
