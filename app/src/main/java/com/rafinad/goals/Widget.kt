package com.rafinad.goals

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val WIDGET_DATE = DateTimeFormatter.ofPattern("d MMMM, EEEE", RU)

// Те же три цвета, что в приложении: бумага, чернила, зелёный акцент. Фон — в widget_background: cornerRadius работает только с Android 12
private val WText = ColorProvider(day = Ink, night = Paper)
private val WMuted = ColorProvider(day = Ink.copy(alpha = 0.62f), night = Paper.copy(alpha = 0.62f))
private val WAccent = ColorProvider(day = Accent, night = Accent)

/** Сколько раз отметки меняли из виджета: открытый экран приложения перечитывает данные, а не затирает их старыми. */
val widgetEdits = mutableIntStateOf(0)

/** Счётчик в состоянии виджета: его изменение заставляет виджет перечитать данные. */
private val VERSION = intPreferencesKey("version")
private val HABIT_ID = ActionParameters.Key<String>("habit")

private data class WidgetData(val today: LocalDate, val day: Day, val habits: List<Habit>, val marks: Map<String, HabitMark>) {
    companion object {
        fun load(context: Context): WidgetData {
            val store = Store(context)
            val today = LocalDate.now()
            return WidgetData(today, store.day(today), store.habits().filter { it.plannedOn(today) }, store.marks(today))
        }
    }
}

/** Виджет «Сегодня»: главная цель дня, дела и привычки на сегодня с отметкой прямо с рабочего стола. */
class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val version = currentState<Preferences>()[VERSION]
            Content(remember(version) { WidgetData.load(context) })
        }
    }

    @Composable
    private fun Content(data: WidgetData) {
        val (today, day, habits, marks) = data
        val tasks = day.work + day.home
        val small = TextStyle(color = WMuted, fontSize = 13.sp)

        Column(
            GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_background)).padding(14.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            Text(today.format(WIDGET_DATE), style = small)
            Spacer(GlanceModifier.height(4.dp))
            Text(
                day.goal.ifBlank { "Главная цель дня не задана" },
                style = TextStyle(color = if (day.goal.isBlank()) WMuted else WText, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                maxLines = 2,
            )
            val summary = listOfNotNull(
                if (tasks.isEmpty()) null else "Дела ${tasks.count { it.done }}/${tasks.size}",
                if (habits.isEmpty()) null else "Привычки ${habits.count { marks[it.id].done() }}/${habits.size}",
            ).joinToString(" · ")
            if (summary.isNotEmpty()) Text(summary, GlanceModifier.padding(top = 4.dp), style = small)
            Spacer(GlanceModifier.height(6.dp))
            LazyColumn(GlanceModifier.fillMaxWidth()) {
                items(habits, itemId = { it.id.hashCode().toLong() }) { h ->
                    CheckBox(
                        checked = marks[h.id].done(),
                        onCheckedChange = actionRunCallback<ToggleHabit>(actionParametersOf(HABIT_ID to h.id)),
                        text = h.name,
                        style = TextStyle(color = WText, fontSize = 15.sp),
                        colors = CheckboxDefaults.colors(checkedColor = WAccent, uncheckedColor = WMuted),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Галочка в виджете: невыполненная привычка отмечается полностью (уровень 10), выполненная — сбрасывается. */
class ToggleHabit : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HABIT_ID] ?: return
        val store = Store(context)
        val habit = store.habits().find { it.id == id } ?: return
        val today = LocalDate.now()
        val marks = store.marks(today)
        val mark = if (marks[id].done()) HabitMark() else HabitMark(10, habit.steps.indices.toSet())
        store.saveMarks(today, marks + (id to mark))
        widgetEdits.intValue++
        refreshWidgets(context)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    // Периодическое обновление (раз в 30 минут) тоже меняет счётчик, чтобы после полуночи виджет показал новый день
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        widgetScope.launch {
            try { refreshWidgets(context) } finally { pending.finish() }
        }
    }
}

private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

suspend fun refreshWidgets(context: Context) {
    val widget = TodayWidget()
    val manager = GlanceAppWidgetManager(context)
    // Список виджетов — у системы: getGlanceIds ищет по имени класса, которое R8 меняет от сборки к сборке
    AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TodayWidgetReceiver::class.java)).forEach {
        val id = manager.getGlanceIdBy(it)
        updateAppWidgetState(context, id) { state -> state[VERSION] = (state[VERSION] ?: 0) + 1 }
        widget.update(context, id)
    }
}

/** Для вызова из приложения: после изменений данных виджет обновится в фоне. */
fun requestWidgetRefresh(context: Context) {
    val app = context.applicationContext
    widgetScope.launch { refreshWidgets(app) }
}
