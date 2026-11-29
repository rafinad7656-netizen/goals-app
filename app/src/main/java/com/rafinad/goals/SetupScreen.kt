package com.rafinad.goals

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Опрос: по одному вопросу на экран, ответ — тапом. В конце — привычки, собранные под человека. */
@Composable
fun SetupScreen(name: String, onDone: (List<Habit>) -> Unit) {
    var answers by rememberSaveable { mutableStateOf(mapOf<String, Int>()) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    // время тренировки не спрашиваем, если спорт не нужен
    val questions = QUESTIONS.filter { !(it.key == "sportTime" && answers["sport"] == NO_SPORT) }
    val c = MaterialTheme.colorScheme

    Surface(Modifier.fillMaxSize(), color = c.background) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton({ step-- }) { Text("← Назад") }
                Spacer(Modifier.weight(1f))
                if (step < questions.size) Text("${step + 1} из ${questions.size}", color = c.onSurfaceVariant)
            }
            LinearProgressIndicator(
                progress = { step.toFloat() / questions.size }, Modifier.fillMaxWidth(),
                color = Accent, trackColor = c.surfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            if (step < questions.size) {
                val q = questions[step]
                if (step == 0) Text("$name, соберём привычки под вас. Это займёт минуту.", color = c.onSurfaceVariant)
                Text(q.text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                q.options.forEachIndexed { i, option ->
                    val chosen = answers[q.key] == i
                    OutlinedButton(
                        { answers = answers + (q.key to i); step++ },
                        Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        shape = CardShape,
                        colors = if (chosen) ButtonDefaults.outlinedButtonColors(containerColor = Accent, contentColor = Paper)
                                 else ButtonDefaults.outlinedButtonColors(contentColor = c.onSurface),
                    ) { Text(option, style = MaterialTheme.typography.bodyLarge) }
                }
            } else {
                val habits = buildHabits(answers)
                Text("Ваш план готов", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                Text("Я буду напоминать о них в нужное время. Всё можно поменять во вкладке «Привычки».", color = c.onSurfaceVariant)
                habits.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(h.icon, income = true)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(h.name, style = MaterialTheme.typography.titleMedium)
                            Text(habitSchedule(h), color = c.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button({ onDone(habits) }, Modifier.fillMaxWidth().height(56.dp), shape = CardShape) { Text("Начать") }
            }
        }
    }
}
