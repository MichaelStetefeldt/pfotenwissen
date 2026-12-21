package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.learn.DayActivity
import io.github.michaelstetefeldt.pfotenwissen.core.learn.WeeklyGoal
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WeeklyGoalTest {
    // Monday, 21 December 2026
    private val monday = LocalDate.of(2026, 12, 21).toEpochDay()

    @Test
    fun `week starts on monday`() {
        assertEquals(DayOfWeek.MONDAY, LocalDate.ofEpochDay(WeeklyGoal.weekStart(monday + 4)).dayOfWeek)
        assertEquals(monday, WeeklyGoal.weekStart(monday + 6))
        assertEquals(monday - 7, WeeklyGoal.weekStart(monday - 1))
    }

    @Test
    fun `a day counts with five questions or one game`() {
        assertTrue(WeeklyGoal.isActive(DayActivity(monday, 5, 3, 0)))
        assertTrue(WeeklyGoal.isActive(DayActivity(monday, 0, 0, 1)))
        assertFalse(WeeklyGoal.isActive(DayActivity(monday, 4, 4, 0)))
    }

    @Test
    fun `goal is reached on enough active days of the same week`() {
        val activities = listOf(
            DayActivity(monday, 5, 5, 0),
            DayActivity(monday + 2, 0, 0, 1),
            DayActivity(monday + 3, 2, 2, 0), // too little
            DayActivity(monday + 7, 10, 10, 0), // next week
        )
        val week = WeeklyGoal.week(monday, activities, goal = 2)
        assertEquals(2, week.activeCount)
        assertTrue(week.reached)
        assertEquals(setOf(0, 2), week.activeWeekdays)
    }

    @Test
    fun `history lists weeks oldest first`() {
        val activities = listOf(DayActivity(monday - 7, 6, 6, 0), DayActivity(monday + 1, 6, 6, 0))
        val history = WeeklyGoal.history(monday + 1, activities, goal = 1, weeks = 3)
        assertEquals(listOf(monday - 14, monday - 7, monday), history.map { it.startDay })
        assertEquals(listOf(false, true, true), history.map { it.reached })
    }

    @Test
    fun `days left and whether the goal is still possible`() {
        assertEquals(7, WeeklyGoal.daysLeft(monday))
        assertEquals(1, WeeklyGoal.daysLeft(monday + 6))
        val week = WeeklyGoal.week(monday, emptyList(), goal = 4)
        assertTrue(WeeklyGoal.stillPossible(week, monday + 3)) // Thu..Sun = 4 days
        assertFalse(WeeklyGoal.stillPossible(week, monday + 4))
    }
}
