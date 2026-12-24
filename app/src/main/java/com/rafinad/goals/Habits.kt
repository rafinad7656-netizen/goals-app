package com.rafinad.goals

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * days — дни недели по плану (1 = пн … 7 = вс), пусто — каждый день.
 * В остальные дни привычку можно выполнить как бонус.
 * reminder — время уведомления "HH:mm" или пусто.
 */
data class Habit(
    val id: String,
    val name: String,
    val icon: String,
    val days: Set<Int> = emptySet(),
    val steps: List<String> = emptyList(),
    val hint: String = "",
    val reminder: String = "",
)

/** level — оценка дня 0–10; steps — индексы выполненных пунктов. */
data class HabitMark(val level: Int = 0, val steps: Set<Int> = emptySet())

const val READING = "reading"

/** Вопрос стартового опроса; ответ — индекс варианта. */
class Question(val key: String, val text: String, val options: List<String>, val default: Int = 0)

const val NO_SPORT = 3

val QUESTIONS = listOf(
    Question("sport", "Сколько раз в неделю хотите заниматься спортом?", listOf("2 раза", "3 раза", "5 раз", "Пока не хочу")),
    Question("sportTime", "Когда вам удобно тренироваться?", listOf("Утром, в 7:00", "Днём, в 13:00", "Вечером, в 19:00"), 2),
    Question("lenses", "Вы носите контактные линзы?", listOf("Да", "Нет")),
    Question("bedtime", "Во сколько начинаете готовиться ко сну?", listOf("21:00", "21:30", "22:00", "23:00"), 1),
    Question("reading", "Любите читать?", listOf("Да, читаю", "Хочу начать", "Нет")),
    Question("growth", "В чём хотите расти каждый день?", listOf("IT и технологии", "В своей профессии", "Пока не нужно")),
    Question("family", "Как часто хотите звонить родным?", listOf("Каждый день", "2 раза в неделю", "Раз в неделю", "Не нужно"), 1),
    Question("mind", "Хотите развивать мышление и лидерство?", listOf("Да", "Нет")),
)

/** Привычки по ответам опроса; без ответа берётся вариант по умолчанию. */
fun buildHabits(answers: Map<String, Int>): List<Habit> {
    fun pick(key: String) = answers[key] ?: QUESTIONS.first { it.key == key }.default
    val sport = pick("sport")
    val growth = pick("growth")
    val family = pick("family")
    return listOfNotNull(
        if (sport == NO_SPORT) null else Habit("sport", "Спорт", "sport",
            listOf(setOf(1, 4), setOf(1, 3, 5), setOf(1, 2, 3, 4, 5))[sport],
            listOf("Жим лёжа", "Турник", "Брусья", "Жим ногами", "Квадрицепсы", "Жим в наклоне", "Бицепс", "Икры", "Плечи"),
            "10 — вся программа", listOf("07:00", "13:00", "19:00")[pick("sportTime")]),
        Habit("hygiene", "Гигиена перед сном", "night", emptySet(),
            if (pick("lenses") == 0) listOf("Снять линзы и надеть очки", "Почистить зубы") else listOf("Почистить зубы"),
            "10 — всё сделано", QUESTIONS.first { it.key == "bedtime" }.options[pick("bedtime")]),
        when (growth) {
            0 -> Habit("it", "Прокачка в IT", "laptop", emptySet(),
                listOf("Прочитать новости", "Посмотреть GitHub", "Изучить новый термин или возможность", "Записать идею"),
                "10 — всё из списка и новая идея")
            1 -> Habit("work", "Рост в профессии", "work", emptySet(),
                listOf("Узнать новое в своей сфере", "Применить на практике", "Записать идею"), "10 — новое знание в деле")
            else -> null
        },
        if (pick("reading") == 2) null else Habit(READING, "Чтение книг", "book", emptySet(), emptyList(), "10 — 60 страниц и больше"),
        if (family == 3) null else Habit("family", "Позвонить родным", "family",
            listOf(emptySet<Int>(), setOf(3, 7), setOf(7))[family], emptyList(), "10 — тёплый долгий разговор", "19:30"),
        if (pick("mind") == 1) null else Habit("mind", "Мышление и лидерство", "spa", emptySet(),
            listOf("Тренинг или обучение", "Работа над поведением в коллективе", "Навыки лидера"),
            "10 — день прожит осознанно"),
    )
}

val DEFAULT_HABITS = buildHabits(emptyMap())

fun Habit.plannedOn(date: LocalDate) = days.isEmpty() || date.dayOfWeek.value in days

/** В этот день по привычке что-то сделано: уровень выше нуля или отмечен хотя бы один пункт. */
fun HabitMark?.done() = this != null && (level > 0 || steps.isNotEmpty())

/** Напоминать только в дни по плану и если сегодня по привычке ещё ничего не отмечено. */
fun shouldRemind(h: Habit, mark: HabitMark?, date: LocalDate) = h.plannedOn(date) && !mark.done()

/** Насколько далеко назад считаем серию и сколько дней истории читаем для статистики. */
const val HISTORY_DAYS = 366L

/**
 * Серия: сколько дней по плану подряд привычка выполнена. Дни не по плану серию не прерывают,
 * сегодняшний ещё не отмеченный день — тоже: до вечера есть время.
 */
fun streak(h: Habit, today: LocalDate, history: Map<LocalDate, Map<String, HabitMark>>): Int {
    var n = 0
    var d = today
    while (d > today.minusDays(HISTORY_DAYS)) {
        if (h.plannedOn(d)) {
            if (history[d]?.get(h.id).done()) n++ else if (d != today) break
        }
        d = d.minusDays(1)
    }
    return n
}

/** Итог месяца: (выполнено дней по плану, всего дней по плану) с начала месяца по сегодня. */
fun monthProgress(h: Habit, month: YearMonth, today: LocalDate, history: Map<LocalDate, Map<String, HabitMark>>): Pair<Int, Int> {
    val last = if (YearMonth.from(today) == month) today else month.atEndOfMonth()
    val planned = generateSequence(month.atDay(1)) { it.plusDays(1) }.takeWhile { it <= last }.filter { h.plannedOn(it) }.toList()
    return planned.count { history[it]?.get(h.id).done() } to planned.size
}

/** Родительный падеж: из 1 дня, из 2 дней, из 21 дня. */
fun ofDays(n: Int) = "$n " + if (n % 10 == 1 && n % 100 != 11) "дня" else "дней"

/** Склонение: 1 день, 2 дня, 5 дней. */
fun days(n: Int) = "$n " + when {
    n % 10 == 1 && n % 100 != 11 -> "день"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "дня"
    else -> "дней"
}

/** Уровень по доле выполненных пунктов. */
fun levelFromSteps(done: Int, total: Int) = if (total == 0) 0 else (done * 10 + total - 1) / total

/** Средний уровень (0–10) по отметкам; null — нечего считать. */
fun averageLevel(levels: List<Int>): Float? = if (levels.isEmpty()) null else levels.average().toFloat()

/** Склонение: 1 раз, 2 раза, 5 раз. */
fun times(n: Int) = "$n " + if (n % 10 in 2..4 && n % 100 !in 12..14) "раза" else "раз"

data class Message(val title: String, val text: String)

/** Личное сообщение «агента» о привычке — для уведомления и карточки на главном экране. */
fun reminderMessage(h: Habit, name: String): Message {
    fun title(t: String) = if (name.isBlank()) t.replaceFirstChar { it.uppercase() } else "$name, $t"
    val steps = h.steps.take(3).joinToString(", ").lowercase() + if (h.steps.size > 3) "…" else ""
    return when (h.id) {
        "sport" -> Message(title("сейчас время для спорта"),
            (if (h.days.isEmpty()) "Вы тренируетесь каждый день" else
                "Вы занимаетесь спортом ${times(h.days.size)} в неделю, а сегодня как раз день спорта") +
                if (steps.isEmpty()) "." else ". В плане: $steps")
        "hygiene" -> Message(title("уже ${h.reminder}, пора готовиться ко сну"),
            if (h.steps.any { "линз" in it.lowercase() }) "Не пора ли снять линзы и надеть очки? Затем почистить зубы перед сном."
            else "Почистите зубы — и можно отдыхать. Хороший сон — половина завтрашнего успеха.")
        "family" -> Message(title("позвоните родным"), "Пара минут разговора — и близким теплее. Кому позвоните сегодня?")
        READING -> Message(title("время почитать"), "Цель — минимум 1 книга в месяц. Даже 10 страниц сегодня приближают её.")
        "it" -> Message(title("время прокачаться в IT"), "Новости, GitHub, новый термин — и запишите идею. 20 минут в день складываются в профессию.")
        "work" -> Message(title("время расти в профессии"), "Узнайте одну новую вещь и сразу примените её.")
        "mind" -> Message(title("минута для развития"), "Что вы сегодня сделали как лидер? Тренинг, разговор с командой или новый навык.")
        else -> Message(title("пора: ${h.name}"), steps.ifBlank { "Маленький шаг сегодня — большой результат завтра." })
    }
}

/** У каждого типа привычки свой мягкий звук; тип — по иконке, так он есть и у своих привычек. */
fun soundOf(h: Habit) = when (h.icon) {
    "sport" -> "sport"
    "night" -> "night"
    "family", "phone", "heart", "child" -> "family"
    "book", "school" -> "reading"
    "laptop", "bulb" -> "it"
    "spa" -> "mind"
    else -> "chime"
}

private val SOUND_RES = mapOf(
    "sport" to R.raw.sound_sport, "night" to R.raw.sound_night, "family" to R.raw.sound_family,
    "reading" to R.raw.sound_reading, "it" to R.raw.sound_it, "mind" to R.raw.sound_mind, "chime" to R.raw.sound_chime,
)

private val SOUND_NAMES = mapOf(
    "sport" to "Спорт", "night" to "Перед сном", "family" to "Родные",
    "reading" to "Чтение", "it" to "Развитие", "mind" to "Мышление", "chime" to "Другие привычки",
)

/** Уведомления о привычках с указанным временем — только в дни по плану. Переустанавливаются каждый день и после перезагрузки. */
object Reminders {
    fun sync(ctx: Context, old: List<Habit>, new: List<Habit>) {
        old.forEach { cancel(ctx, it.id) }
        new.filter { it.reminder.isNotBlank() }.forEach { schedule(ctx, it) }
    }

    fun scheduleAll(ctx: Context) = Store(ctx).habits().filter { it.reminder.isNotBlank() }.forEach { schedule(ctx, it) }

    fun schedule(ctx: Context, habit: Habit) {
        val time = runCatching { LocalTime.parse(habit.reminder) }.getOrNull() ?: return
        var at = LocalDate.now().atTime(time)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // inexact window: exact alarms need a special permission that Play restricts
        ctx.getSystemService(AlarmManager::class.java)
            .setWindow(AlarmManager.RTC_WAKEUP, ms, 5 * 60_000L, pending(ctx, habit.id))
    }

    private fun cancel(ctx: Context, id: String) = ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx, id))

    private fun pending(ctx: Context, id: String) = PendingIntent.getBroadcast(
        ctx, id.hashCode(),
        Intent(ctx, ReminderReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Канал на каждый звук: звук канала после создания изменить нельзя. */
    private fun channel(ctx: Context, nm: NotificationManager, sound: String): String {
        val id = "habit_$sound"
        if (nm.getNotificationChannel(id) == null) {
            nm.deleteNotificationChannel("habits") // канал прошлой версии без своего звука
            nm.createNotificationChannel(NotificationChannel(id, SOUND_NAMES.getValue(sound), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(Uri.parse("android.resource://${ctx.packageName}/${SOUND_RES.getValue(sound)}"),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            })
        }
        return id
    }

    fun show(ctx: Context, habit: Habit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val msg = reminderMessage(habit, Store(ctx).profile()?.name.orEmpty())
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(habit.id.hashCode(), Notification.Builder(ctx, channel(ctx, nm, soundOf(habit)))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(msg.title)
            .setContentText(msg.text)
            .setStyle(Notification.BigTextStyle().bigText(msg.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) return Reminders.scheduleAll(ctx)
        val store = Store(ctx)
        val habit = store.habits().find { it.id == intent.getStringExtra("id") } ?: return
        if (habit.reminder.isBlank()) return
        val today = LocalDate.now()
        if (shouldRemind(habit, store.marks(today)[habit.id], today)) Reminders.show(ctx, habit)
        Reminders.schedule(ctx, habit) // next day
    }
}
