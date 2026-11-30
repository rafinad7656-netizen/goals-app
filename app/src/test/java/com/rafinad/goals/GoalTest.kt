package com.rafinad.goals

import org.junit.Assert.assertEquals
import org.junit.Test

class GoalTest {
    @Test fun progress() {
        assertEquals(0f, Goal("a").progress)
        assertEquals(0.5f, Goal("a", listOf(Task("x", true), Task("y"))).progress)
    }

    @Test fun balanceCountsIncomeMinusExpense() {
        assertEquals(0L, balance(emptyList()))
        assertEquals(700L, balance(listOf(Money(1000, true, "", "2026-11-19"), Money(300, false, "", "2026-11-19"))))
    }

    @Test fun totalsGroupByCategoryAndSortDesc() {
        val items = listOf(
            Money(100, false, "", "2026-11-19", "Семья", "👧"),
            Money(500, false, "", "2026-11-19", "Работа", "💻"),
            Money(200, false, "", "2026-11-19", "Семья", "👧"),
            Money(9000, true, "", "2026-11-19", "Зарплата", "💼"),
        )
        assertEquals(
            listOf(CategoryTotal("💻", "Работа", 500), CategoryTotal("👧", "Семья", 300)),
            totalsByCategory(items, income = false),
        )
    }

    @Test fun greetingByHour() {
        assertEquals("Доброе утро", greeting(8))
        assertEquals("Добрый день", greeting(13))
        assertEquals("Добрый вечер", greeting(20))
        assertEquals("Доброй ночи", greeting(2))
    }

    @Test fun birthdayMatchesDayAndMonthOnly() {
        val today = java.time.LocalDate.of(2026, 11, 20)
        assertEquals(true, isBirthday("1995-11-20", today))
        assertEquals(false, isBirthday("1995-11-21", today))
        assertEquals(false, isBirthday("", today))
    }

    @Test fun nudgeByHour() {
        assertEquals(null, nudgeKind(21))
        assertEquals(NudgeKind.EVENING, nudgeKind(22))
        assertEquals(NudgeKind.EVENING, nudgeKind(23))
        assertEquals(NudgeKind.NIGHT, nudgeKind(0))
        assertEquals(NudgeKind.NIGHT, nudgeKind(4))
        assertEquals(NudgeKind.MORNING, nudgeKind(5))
        assertEquals(null, nudgeKind(11))
    }

    @Test fun expensesSummedPerDay() {
        val items = listOf(
            Money(100, false, "", "2026-11-20"),
            Money(250, false, "", "2026-11-20"),
            Money(5000, true, "", "2026-11-20"),
            Money(40, false, "", "2026-11-21"),
        )
        assertEquals(mapOf("2026-11-20" to 350L, "2026-11-21" to 40L), expensesByDay(items))
    }

    @Test fun compactAmounts() {
        assertEquals("450", compact(450))
        assertEquals("12к", compact(12_500))
        assertEquals("1,2м", compact(1_250_000))
    }

    @Test fun habitPlannedOnItsDaysOnly() {
        val sport = DEFAULT_HABITS.first { it.id == "sport" }
        val monday = java.time.LocalDate.of(2026, 11, 23)
        assertEquals(true, sport.plannedOn(monday))
        assertEquals(false, sport.plannedOn(monday.plusDays(1)))   // вт
        assertEquals(true, sport.plannedOn(monday.plusDays(3)))    // чт
        assertEquals(true, Habit("x", "x", "").plannedOn(monday.plusDays(5))) // каждый день
    }

    @Test fun levelFromStepsRoundsUp() {
        assertEquals(0, levelFromSteps(0, 9))
        assertEquals(2, levelFromSteps(1, 9))
        assertEquals(5, levelFromSteps(1, 2))
        assertEquals(10, levelFromSteps(9, 9))
        assertEquals(0, levelFromSteps(0, 0))
    }

    @Test fun averageLevelOfNothingIsNull() {
        assertEquals(null, averageLevel(emptyList()))
        assertEquals(5f, averageLevel(listOf(4, 6)))
    }

    @Test fun setupBuildsHabitsFromAnswers() {
        val h = buildHabits(mapOf("sport" to 1, "sportTime" to 0, "lenses" to 1, "reading" to 2, "growth" to 1, "family" to 2, "mind" to 1))
        assertEquals(listOf("sport", "hygiene", "work", "family"), h.map { it.id })
        assertEquals(setOf(1, 3, 5), h[0].days)
        assertEquals("07:00", h[0].reminder)
        assertEquals(listOf("Почистить зубы"), h[1].steps)
        assertEquals(setOf(7), h[3].days)
        assertEquals(false, buildHabits(mapOf("sport" to NO_SPORT)).any { it.id == "sport" })
    }

    @Test fun agentMessages() {
        val sport = DEFAULT_HABITS.first { it.id == "sport" }
        val m = reminderMessage(sport, "Аня")
        assertEquals("Аня, сейчас время для спорта", m.title)
        assertEquals(true, m.text.startsWith("Вы занимаетесь спортом 2 раза в неделю, а сегодня как раз день спорта"))
        val hygiene = reminderMessage(DEFAULT_HABITS.first { it.id == "hygiene" }, "")
        assertEquals("Уже 21:30, пора готовиться ко сну", hygiene.title)
        assertEquals(true, "линзы" in hygiene.text)
        assertEquals("3 раза", times(3)); assertEquals("5 раз", times(5)); assertEquals("1 раз", times(1)); assertEquals("12 раз", times(12))
    }

    @Test fun soundsDifferByHabitType() {
        assertEquals(DEFAULT_HABITS.size, DEFAULT_HABITS.map { soundOf(it) }.toSet().size)
    }

    @Test fun categoriesGetDistinctColors() {
        val colors = DEFAULT_CATEGORIES.map { DEFAULT_CATEGORIES.colorOf(it.name) }
        assertEquals(colors.size, colors.toSet().size)
        assertEquals(null, DEFAULT_CATEGORIES.colorOf(""))
    }

    @Test fun listHelpers() {
        assertEquals(listOf(1, 9, 3), listOf(1, 2, 3).replace(1, 9))
        assertEquals(listOf(1, 3), listOf(1, 2, 3).without(1))
    }
}
