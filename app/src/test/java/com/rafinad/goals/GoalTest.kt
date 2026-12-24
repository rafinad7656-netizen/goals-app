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

    @Test fun backupRoundTripKeepsTypes() {
        val entries = mapOf(
            "money" to "[{\"amount\":100}]", "start_balance" to 5_000_000_000L, "books_2026-12" to 3,
            "flag" to true, "data.corrupt" to "broken",
        )
        val restored = Backup.decode(Backup.encode(entries))
        assertEquals(entries - "data.corrupt", restored)
        assertEquals(true, restored["start_balance"] is Long)
        assertEquals(true, restored["books_2026-12"] is Int)
    }

    @Test fun backupRejectsForeignFiles() {
        for (text in listOf("{}", "not json", "{\"app\":\"other\",\"version\":1,\"data\":{}}",
                "{\"app\":\"com.rafinad.goals\",\"version\":99,\"data\":{}}")) {
            assertEquals(text, true, runCatching { Backup.decode(text) }.exceptionOrNull() is IllegalArgumentException)
        }
    }

    @Test fun noReminderWhenAlreadyDoneToday() {
        val monday = java.time.LocalDate.of(2026, 11, 23)
        val sport = DEFAULT_HABITS.first { it.id == "sport" }
        assertEquals(true, shouldRemind(sport, null, monday))
        assertEquals(true, shouldRemind(sport, HabitMark(), monday))
        assertEquals(false, shouldRemind(sport, HabitMark(level = 4), monday))
        assertEquals(false, shouldRemind(sport, HabitMark(steps = setOf(0)), monday))
        assertEquals(false, shouldRemind(sport, null, monday.plusDays(1))) // вторник — не по плану
    }

    @Test fun streakSkipsUnplannedDaysAndUnmarkedToday() {
        val sport = DEFAULT_HABITS.first { it.id == "sport" } // пн и чт
        val thu = java.time.LocalDate.of(2026, 11, 26)
        val done = mapOf("sport" to HabitMark(level = 5))
        val history = mapOf(thu to done, thu.minusDays(3) to done, thu.minusDays(7) to done) // чт, пн, прошлый чт
        assertEquals(3, streak(sport, thu, history))
        // сегодня пятница — не по плану, серия та же
        assertEquals(3, streak(sport, thu.plusDays(1), history))
        // в пн ещё не отмечено — серия держится до вечера
        assertEquals(3, streak(sport, thu.plusDays(4), history))
        // пропущенный пн прерывает серию
        assertEquals(1, streak(sport, thu, history - thu.minusDays(3)))
        assertEquals(0, streak(sport, thu, emptyMap()))
    }

    @Test fun monthProgressCountsPlannedDaysUpToToday() {
        val sport = DEFAULT_HABITS.first { it.id == "sport" }
        val today = java.time.LocalDate.of(2026, 11, 10) // вт; по плану были пн 2, чт 5, пн 9
        val history = mapOf(java.time.LocalDate.of(2026, 11, 2) to mapOf("sport" to HabitMark(steps = setOf(1))))
        assertEquals(1 to 3, monthProgress(sport, java.time.YearMonth.of(2026, 11), today, history))
    }

    @Test fun dayDeclension() {
        assertEquals("1 день", days(1)); assertEquals("3 дня", days(3)); assertEquals("5 дней", days(5))
        assertEquals("11 дней", days(11)); assertEquals("21 день", days(21)); assertEquals("22 дня", days(22))
        assertEquals("24 дней", ofDays(24)); assertEquals("21 дня", ofDays(21)); assertEquals("11 дней", ofDays(11))
    }

    @Test fun deadlineTexts() {
        val today = java.time.LocalDate.of(2026, 12, 24)
        assertEquals(DeadlineInfo("осталось 7 дней", false), deadlineInfo("2026-12-31", today))
        assertEquals(DeadlineInfo("срок сегодня", false), deadlineInfo("2026-12-24", today))
        assertEquals(DeadlineInfo("просрочено на 2 дня", true), deadlineInfo("2026-12-22", today))
        assertEquals(null, deadlineInfo("", today))
    }
}
