package com.rafinad.goals

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DEADLINE_FORMAT = DateTimeFormatter.ofPattern("d MMMM yyyy", RU)

@Composable
fun GoalsScreen(store: Store) {
    var goals by remember { mutableStateOf(store.goals()) }
    var expanded by remember { mutableStateOf<Int?>(null) }
    var deleting by remember { mutableStateOf<Int?>(null) }
    var pickingDeadline by remember { mutableStateOf<Int?>(null) }
    fun update(new: List<Goal>) { goals = new; store.saveGoals(new) }
    val c = MaterialTheme.colorScheme
    val today = LocalDate.now()

    pickingDeadline?.let { i ->
        val goal = goals[i]
        val current = runCatching { LocalDate.parse(goal.deadline) }.getOrNull()
        DatePick(current, { pickingDeadline = null }, displayed = current ?: today) {
            update(goals.replace(i, goal.copy(deadline = it.toString())))
        }
    }

    deleting?.let { i ->
        val goal = goals[i]
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить цель?") },
            text = { Text("«${goal.title}» и все её шаги (${goal.tasks.size}) будут удалены.") },
            confirmButton = {
                TextButton({ update(goals.without(i)); expanded = null; deleting = null }) { Text("Удалить", color = Expense) }
            },
            dismissButton = { TextButton({ deleting = null }) { Text("Отмена") } },
            shape = CardShape,
            containerColor = c.surface,
        )
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle("Цели") }
        item { Section("Новая цель") { AddRow("Чего хочу достичь") { update(goals + Goal(it)) } } }
        itemsIndexed(goals) { i, goal ->
            Surface(
                onClick = { expanded = if (expanded == i) null else i },
                modifier = Modifier.fillMaxWidth(), shape = CardShape, color = c.surface,
            ) {
                Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(goal.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("${goal.tasks.count { it.done }}/${goal.tasks.size}", color = c.onSurfaceVariant)
                        IconButton({
                            // цель без шагов удаляем сразу, с шагами — после подтверждения
                            if (goal.tasks.isEmpty()) { update(goals.without(i)); expanded = null } else deleting = i
                        }) {
                            Icon(Icons.Default.Close, "Удалить цель", tint = c.onSurfaceVariant)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { goal.progress },
                        modifier = Modifier.fillMaxWidth().padding(end = 12.dp).height(4.dp).clip(CircleShape),
                        color = Accent, trackColor = c.surfaceVariant,
                    )
                    val info = deadlineInfo(goal.deadline, today)
                    // выполненной цели срок уже не грозит
                    val late = info?.overdue == true && goal.progress < 1f
                    if (info != null) Text(
                        "до ${LocalDate.parse(goal.deadline).format(DEADLINE_FORMAT)} · ${info.text}",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                        color = if (late) Expense else c.onSurfaceVariant,
                    )
                    if (expanded == i) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ pickingDeadline = i }, contentPadding = PaddingValues(0.dp)) {
                                Text(if (goal.deadline.isBlank()) "Поставить срок" else "Изменить срок", color = Accent)
                            }
                            if (goal.deadline.isNotBlank()) TextButton({ update(goals.replace(i, goal.copy(deadline = ""))) }) {
                                Text("Убрать срок", color = c.onSurfaceVariant)
                            }
                        }
                        TaskList(goal.tasks, "Добавить шаг") { update(goals.replace(i, goal.copy(tasks = it))) }
                    }
                }
            }
        }
    }
}
