package com.abdullah.glasstodo

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import java.util.UUID

class AddTodoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // سطر واحد بيبان في اللوجكات: لو الزرار مش بيوصل خالص، السطر ده مش هيظهر
        Log.i("GlassTodoWidget", "AddTodoActivity opened from widget")
        enableEdgeToEdge()
        val activity = this@AddTodoActivity

        setContent {
            AppTheme(TodoStore.theme(activity)) {
                TodoComposerSheet(
                    onDismiss = { activity.finish() },
                    onSave = { value, emoji, tag, due, at ->
                        if (value.isNotEmpty()) {
                            TodoStore.save(
                                activity,
                                listOf(Todo(UUID.randomUUID().toString(), value, false, dueDate = due, tag = tag, emoji = emoji, time = at)) + TodoStore.load(activity),
                            )
                            TodoWidgetProvider.refresh(activity.applicationContext)
                            Reminders.schedule(activity.applicationContext)
                            TodoRepository.sync(activity.applicationContext)
                        }
                        activity.finish()
                    },
                )
            }
        }
    }
}
