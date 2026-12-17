package com.rafinad.goals

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Сохранение всех данных в файл и восстановление — чтобы перенести их на новый телефон. */
@Composable
fun BackupSection(store: Store, canSave: Boolean = true) {
    val ctx = LocalContext.current
    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()
    var restoring by remember { mutableStateOf<String?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(store.exportBackup().toByteArray()) } }
            .onSuccess { toast("Копия сохранена") }
            .onFailure { toast("Не удалось сохранить копию") }
    }
    // */*: файл, пересланный через мессенджер, часто теряет тип application/json
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.bufferedReader().readText() } }
            .onSuccess { text ->
                runCatching { Backup.decode(text) }
                    .onSuccess { restoring = text }
                    .onFailure { toast(it.message ?: "Это не резервная копия") }
            }
            .onFailure { toast("Не удалось открыть файл") }
    }

    Section(if (canSave) "Резервная копия" else "Уже пользовались приложением?") {
        Text(
            if (canSave) "Сохраните все данные в файл — например, в Google Диск или Telegram — и восстановите их на новом телефоне."
            else "Восстановите цели, привычки и финансы из файла резервной копии со старого телефона.",
            Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canSave) OutlinedButton({ save.launch("goals-backup-${LocalDate.now()}.json") }, Modifier.weight(1f)) {
                Text("Сохранить")
            }
            OutlinedButton({ open.launch(arrayOf("*/*")) }, Modifier.weight(1f)) { Text("Восстановить") }
        }
    }

    restoring?.let { text ->
        AlertDialog(
            onDismissRequest = { restoring = null },
            title = { Text("Восстановить данные?") },
            text = { Text("Все текущие цели, дела, привычки и финансы на этом телефоне заменятся данными из копии.") },
            confirmButton = {
                TextButton({
                    restoring = null
                    val oldHabits = store.habits()
                    store.importBackup(text)
                    Reminders.sync(ctx, oldHabits, store.habits())
                    // Чистый перезапуск: экраны перечитают данные, а не покажут сохранённое состояние
                    ctx.startActivity(Intent(ctx, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                }) { Text("Восстановить") }
            },
            dismissButton = { TextButton({ restoring = null }) { Text("Отмена") } },
            shape = CardShape,
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}
