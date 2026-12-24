package br.com.readingmax.domain

import java.time.LocalDate

enum class Period {
    WEEK, MONTH, YEAR, ALL;

    fun start(today: LocalDate): LocalDate = when (this) {
        WEEK -> today.minusDays(today.dayOfWeek.value - 1L)
        MONTH -> today.withDayOfMonth(1)
        YEAR -> today.withDayOfYear(1)
        ALL -> LocalDate.ofEpochDay(0)
    }
}

data class Insights(
    val activeDays: Int,
    val time: Long,
    val readings: Int,
    val uniqueBooks: Int,
    val pages: Long,
    val audio: Long,
    val printTime: Long,
    val digitalTime: Long,
    val listeningTime: Long,
    val sessions: List<Session>,
)

fun Library.insights(period: Period, today: LocalDate): Insights {
    val days = period.start(today).toEpochDay()..today.toEpochDay()
    val logs = sessions.filter { it.day in days }
    val finished = readings.filter { it.finishedOn?.let { day -> day in days } == true }
    val formats = logs.groupBy { bookFor(it).format }
    fun progress(format: Format) = formats[format].orEmpty().sumOf { it.delta.coerceAtLeast(0).toLong() }
    fun time(format: Format) = formats[format].orEmpty().sumOf { it.seconds.toLong() }
    return Insights(
        logs.distinctBy { it.day }.size, logs.sumOf { it.seconds.toLong() },
        finished.size, finished.distinctBy { it.bookId }.size,
        progress(Format.PRINT), progress(Format.AUDIO),
        time(Format.PRINT), time(Format.DIGITAL), time(Format.AUDIO), logs,
    )
}
