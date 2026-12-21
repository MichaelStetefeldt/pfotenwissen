package io.github.michaelstetefeldt.pfotenwissen.core.learn

import java.time.DayOfWeek
import java.time.LocalDate

data class DayActivity(val epochDay: Long, val questions: Int, val correct: Int, val games: Int)

/**
 * Weekly goal instead of a daily streak: "learn briefly on N of 7 days".
 * A missed day never breaks anything – only the current week counts, and every week starts fresh.
 */
object WeeklyGoal {
    /** A day counts once this many questions were answered … */
    const val MIN_QUESTIONS = 5

    /** … or at least one mini-game was played. */
    const val MIN_GAMES = 1

    fun isActive(day: DayActivity): Boolean = day.questions >= MIN_QUESTIONS || day.games >= MIN_GAMES

    /** Epoch day of the Monday that starts the week containing [epochDay]. */
    fun weekStart(epochDay: Long): Long =
        LocalDate.ofEpochDay(epochDay).with(DayOfWeek.MONDAY).toEpochDay()

    data class Week(val startDay: Long, val activeDays: List<Long>, val goal: Int) {
        val activeCount: Int get() = activeDays.size
        val reached: Boolean get() = activeCount >= goal

        /** Monday = 0 … Sunday = 6 */
        val activeWeekdays: Set<Int> get() = activeDays.map { (it - startDay).toInt() }.toSet()
    }

    fun week(startDay: Long, activities: List<DayActivity>, goal: Int): Week {
        val days = activities
            .filter { it.epochDay in startDay until startDay + 7 && isActive(it) }
            .map { it.epochDay }
            .distinct()
            .sorted()
        return Week(startDay, days, goal.coerceIn(1, 7))
    }

    /** The current week and the [weeks] - 1 weeks before it, oldest first. */
    fun history(today: Long, activities: List<DayActivity>, goal: Int, weeks: Int): List<Week> {
        val current = weekStart(today)
        return (weeks - 1 downTo 0).map { back -> week(current - 7L * back, activities, goal) }
    }

    /** Days left in the current week including today. */
    fun daysLeft(today: Long): Int = 7 - (today - weekStart(today)).toInt()

    /** Whether the goal can still be reached this week. */
    fun stillPossible(week: Week, today: Long): Boolean {
        val todayCounted = today in week.activeDays
        val remaining = daysLeft(today) - if (todayCounted) 1 else 0
        return week.activeCount + remaining >= week.goal
    }
}
