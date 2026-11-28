package com.abdullah.glasstodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class AddTodoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val activity = this@AddTodoActivity

        setContent {
            AppTheme(TodoStore.theme(activity)) {
                TodoComposerSheet(
                    onDismiss = { activity.finish() },
                    onSave = { value ->
                        if (value.isNotEmpty()) {
                            TodoStore.save(
                                activity,
                                listOf(Todo(System.currentTimeMillis(), value, false)) + TodoStore.load(activity),
                            )
                            TodoWidgetProvider.refresh(activity.applicationContext)
                        }
                        activity.finish()
                    },
                )
            }
        }
    }
}
