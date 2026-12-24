package com.rafinad.goals

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

data class Task(val title: String, val done: Boolean = false)

/** deadline — ISO yyyy-MM-dd или пусто. */
data class Goal(val title: String, val tasks: List<Task> = emptyList(), val deadline: String = "") {
    val progress: Float
        get() = if (tasks.isEmpty()) 0f else tasks.count { it.done }.toFloat() / tasks.size
}

/** Сколько осталось до срока: «осталось 7 дней», «срок сегодня», «просрочено на 2 дня»; overdue — для красного цвета. */
data class DeadlineInfo(val text: String, val overdue: Boolean)

fun deadlineInfo(deadline: String, today: LocalDate): DeadlineInfo? {
    val d = runCatching { LocalDate.parse(deadline) }.getOrNull() ?: return null
    val left = java.time.temporal.ChronoUnit.DAYS.between(today, d).toInt()
    return when {
        left > 0 -> DeadlineInfo("осталось ${days(left)}", false)
        left == 0 -> DeadlineInfo("срок сегодня", false)
        else -> DeadlineInfo("просрочено на ${days(-left)}", true)
    }
}

data class Day(
    val goal: String = "",
    val postulate: String = "",
    val work: List<Task> = emptyList(),
    val home: List<Task> = emptyList(),
)

/** amount — целые тенге; date — ISO yyyy-MM-dd; category/icon копируются, чтобы запись пережила удаление категории. */
data class Money(
    val amount: Long,
    val income: Boolean,
    val note: String,
    val date: String,
    val category: String = "",
    val icon: String = "",
)

data class Category(val name: String, val icon: String, val income: Boolean)

val DEFAULT_CATEGORIES = listOf(
    Category("Зарплата", "work", true),
    Category("Аренда", "home", true),
    Category("Семья", "family", false),
    Category("Работа", "laptop", false),
    Category("Продукты", "cart", false),
)

/** birthday — ISO yyyy-MM-dd или пусто. */
data class Profile(val name: String, val birthday: String, val occupation: String, val reason: String)

fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Доброе утро"
    in 12..16 -> "Добрый день"
    in 17..22 -> "Добрый вечер"
    else -> "Доброй ночи"
}

// shortcut: рождённые 29 февраля не получат поздравление в невисокосный год
fun isBirthday(birthday: String, today: LocalDate): Boolean {
    if (birthday.isBlank()) return false
    val b = LocalDate.parse(birthday)
    return b.month == today.month && b.dayOfMonth == today.dayOfMonth
}

data class CategoryTotal(val icon: String, val name: String, val total: Long)

fun balance(items: List<Money>): Long = items.sumOf { if (it.income) it.amount else -it.amount }

/** Сумма расходов по дням: ключ — ISO-дата. */
fun expensesByDay(items: List<Money>): Map<String, Long> =
    items.filter { !it.income }.groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.amount } }

/** Короткая запись суммы для клетки календаря: 450, 12к, 1,2м. */
fun compact(v: Long): String = when {
    v < 1_000 -> "$v"
    v < 1_000_000 -> "${v / 1_000}к"
    else -> "${v / 1_000_000},${v % 1_000_000 / 100_000}м"
}

fun totalsByCategory(items: List<Money>, income: Boolean): List<CategoryTotal> = items
    .filter { it.income == income }
    .groupBy { it.icon to it.category }
    .map { (k, v) -> CategoryTotal(k.first, k.second, v.sumOf { it.amount }) }
    .sortedByDescending { it.total }

fun <T> List<T>.replace(i: Int, v: T) = toMutableList().also { it[i] = v }
fun <T> List<T>.without(i: Int) = filterIndexed { j, _ -> j != i }

/**
 * Резервная копия: каждое значение SharedPreferences с типом, чтобы восстановить его один в один.
 * {"app": "com.rafinad.goals", "version": 1, "data": {"money": {"t": "s", "v": "[...]"}, "start_balance": {"t": "l", "v": 0}}}
 */
object Backup {
    const val APP = "com.rafinad.goals"
    const val VERSION = 1

    fun encode(entries: Map<String, *>): String {
        val data = JSONObject()
        entries.toSortedMap().forEach { (key, value) ->
            if (key.endsWith(".corrupt")) return@forEach
            val type = when (value) {
                is String -> "s"
                is Long -> "l"
                is Int -> "i"
                is Boolean -> "b"
                is Float -> "f"
                else -> return@forEach // наборы строк приложение не хранит
            }
            data.put(key, JSONObject().put("t", type).put("v", if (value is Float) value.toDouble() else value))
        }
        return JSONObject().put("app", APP).put("version", VERSION).put("data", data).toString(1)
    }

    /** @throws IllegalArgumentException если это не копия приложения или она повреждена. */
    fun decode(text: String): Map<String, Any> = try {
        val root = JSONObject(text)
        require(root.optString("app") == APP) { "Это не резервная копия «Цели и задачи»" }
        require(root.getInt("version") <= VERSION) { "Копия из более новой версии приложения — обновите приложение" }
        val data = root.getJSONObject("data")
        data.keys().asSequence().associateWith { key ->
            val o = data.getJSONObject(key)
            when (val t = o.getString("t")) {
                "s" -> o.getString("v")
                "l" -> o.getLong("v")
                "i" -> o.getInt("v")
                "b" -> o.getBoolean("v")
                "f" -> o.getDouble("v").toFloat()
                else -> throw IllegalArgumentException("Неизвестный тип значения: $t")
            }
        }
    } catch (e: JSONException) {
        throw IllegalArgumentException("Файл повреждён или это не резервная копия", e)
    }
}

/** Всё хранится в SharedPreferences JSON-строками: цели, каждый день отдельно, финансы. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("goals", Context.MODE_PRIVATE)

    fun goals(): List<Goal> = read(GOALS) { raw ->
        objects(JSONArray(raw)).map { Goal(it.getString("title"), tasks(it.optJSONArray("tasks")), it.optString("deadline")) }
    } ?: emptyList()

    fun saveGoals(goals: List<Goal>) = write(GOALS, JSONArray(goals.map {
        JSONObject().put("title", it.title).put("tasks", tasksJson(it.tasks)).put("deadline", it.deadline)
    }))

    fun day(date: LocalDate): Day = read(dayKey(date)) { raw ->
        val o = JSONObject(raw)
        Day(o.optString("goal"), o.optString("postulate"), tasks(o.optJSONArray("work")), tasks(o.optJSONArray("home")))
    } ?: Day()

    fun saveDay(date: LocalDate, d: Day) = write(dayKey(date), JSONObject()
        .put("goal", d.goal).put("postulate", d.postulate)
        .put("work", tasksJson(d.work)).put("home", tasksJson(d.home)))

    /** Дни, в которых есть хотя бы одно дело — для точек в календаре. */
    fun busyDays(): Set<LocalDate> = prefs.all.keys
        .filter { DAY_KEY.matches(it) }
        .map { LocalDate.parse(it.removePrefix("day_")) }
        .filter { day(it).let { d -> d.work.isNotEmpty() || d.home.isNotEmpty() } }
        .toSet()

    fun money(): List<Money> = read(MONEY) { raw ->
        objects(JSONArray(raw)).map {
            Money(it.getLong("amount"), it.getBoolean("income"), it.optString("note"), it.getString("date"),
                it.optString("category"), it.optString("emoji"))
        }
    } ?: emptyList()

    fun saveMoney(items: List<Money>) = write(MONEY, JSONArray(items.map {
        JSONObject().put("amount", it.amount).put("income", it.income).put("note", it.note).put("date", it.date)
            .put("category", it.category).put("emoji", it.icon)
    }))

    /** Баланс = startBalance + все доходы − все расходы. */
    fun startBalance(): Long = prefs.getLong(START_BALANCE, 0L)

    fun saveStartBalance(v: Long) = prefs.edit().putLong(START_BALANCE, v).apply()

    fun profile(): Profile? = read(PROFILE) { raw ->
        val o = JSONObject(raw)
        Profile(o.getString("name"), o.optString("birthday"), o.optString("occupation"), o.optString("reason"))
    }

    fun saveProfile(p: Profile) = write(PROFILE, JSONObject()
        .put("name", p.name).put("birthday", p.birthday).put("occupation", p.occupation).put("reason", p.reason))

    fun categories(): List<Category> = read(CATEGORIES) { raw ->
        objects(JSONArray(raw)).map { Category(it.getString("name"), it.getString("emoji"), it.getBoolean("income")) }
    } ?: DEFAULT_CATEGORIES

    fun saveCategories(cats: List<Category>) = write(CATEGORIES, JSONArray(cats.map {
        JSONObject().put("name", it.name).put("emoji", it.icon).put("income", it.income)
    }))

    fun habits(): List<Habit> = read(HABITS) { raw ->
        objects(JSONArray(raw)).map {
            Habit(
                it.getString("id"), it.getString("name"), it.optString("icon"),
                ints(it.optJSONArray("days")).toSet(), strings(it.optJSONArray("steps")),
                it.optString("hint"), it.optString("reminder"),
            )
        }
    } ?: DEFAULT_HABITS

    /** false — пользователь ещё не прошёл опрос и не менял привычки. */
    fun hasHabits() = prefs.contains(HABITS)

    fun saveHabits(habits: List<Habit>) = write(HABITS, JSONArray(habits.map {
        JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon)
            .put("days", JSONArray(it.days.sorted())).put("steps", JSONArray(it.steps))
            .put("hint", it.hint).put("reminder", it.reminder)
    }))

    /** Отметки привычек за день: id привычки → уровень 0–10 и выполненные пункты. */
    fun marks(date: LocalDate): Map<String, HabitMark> = read("habits_$date") { raw ->
        val o = JSONObject(raw)
        o.keys().asSequence().associateWith { id ->
            val m = o.getJSONObject(id)
            HabitMark(m.optInt("level"), ints(m.optJSONArray("steps")).toSet())
        }
    } ?: emptyMap()

    fun saveMarks(date: LocalDate, marks: Map<String, HabitMark>) = write("habits_$date", JSONObject().apply {
        marks.forEach { (id, m) -> put(id, JSONObject().put("level", m.level).put("steps", JSONArray(m.steps.sorted()))) }
    })

    /** Отметки привычек за последние HISTORY_DAYS дней — для серий и итогов месяца. */
    fun history(today: LocalDate): Map<LocalDate, Map<String, HabitMark>> =
        (0L until HISTORY_DAYS).map { today.minusDays(it) }.associateWith { marks(it) }

    fun books(month: YearMonth): Int = prefs.getInt("books_$month", 0)

    fun saveBooks(month: YearMonth, n: Int) = prefs.edit().putInt("books_$month", n).apply()

    /** Все данные приложения одним JSON — для файла резервной копии. */
    fun exportBackup(): String = Backup.encode(prefs.all)

    /** Заменяет все данные содержимым копии. Сначала разбирает файл целиком, чтобы битый файл ничего не стёр. */
    fun importBackup(text: String) {
        val entries = Backup.decode(text)
        val edit = prefs.edit().clear()
        entries.forEach { (k, v) ->
            when (v) {
                is String -> edit.putString(k, v)
                is Long -> edit.putLong(k, v)
                is Int -> edit.putInt(k, v)
                is Boolean -> edit.putBoolean(k, v)
                is Float -> edit.putFloat(k, v)
            }
        }
        edit.commit() // синхронно: сразу после восстановления приложение перезапускается и читает данные
    }

    private fun ints(arr: JSONArray?) = if (arr == null) emptyList() else (0 until arr.length()).map { arr.getInt(it) }

    private fun strings(arr: JSONArray?) = if (arr == null) emptyList() else (0 until arr.length()).map { arr.getString(it) }

    private fun <T> read(key: String, parse: (String) -> T): T? {
        val raw = prefs.getString(key, null) ?: return null
        return try {
            parse(raw)
        } catch (e: JSONException) {
            // keep the broken data so the next save doesn't wipe it for good
            prefs.edit().putString("$key.corrupt", raw).apply()
            null
        }
    }

    private fun write(key: String, value: Any) = prefs.edit().putString(key, value.toString()).apply()

    private fun objects(arr: JSONArray) = (0 until arr.length()).map { arr.getJSONObject(it) }

    private fun tasks(arr: JSONArray?) =
        if (arr == null) emptyList() else objects(arr).map { Task(it.getString("title"), it.getBoolean("done")) }

    private fun tasksJson(tasks: List<Task>) =
        JSONArray(tasks.map { JSONObject().put("title", it.title).put("done", it.done) })

    private fun dayKey(date: LocalDate) = "day_$date"

    private companion object {
        const val GOALS = "data" // старый ключ, чтобы сохранённые цели не пропали
        const val MONEY = "money"
        const val CATEGORIES = "categories"
        const val PROFILE = "profile"
        const val START_BALANCE = "start_balance"
        const val HABITS = "habits"
        val DAY_KEY = Regex("day_\\d{4}-\\d{2}-\\d{2}")
    }
}
