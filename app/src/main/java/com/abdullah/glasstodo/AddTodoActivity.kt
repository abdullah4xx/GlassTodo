package com.abdullah.glasstodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class AddTodoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val theme = TodoStore.theme(this)
        val p = paletteOf(theme)
        val sheet = if (theme == ThemeType.GLASS) Color(0xF22B3038) else p.card
        val field = if (theme == ThemeType.LIGHT) Color(0xFFF0F1F4) else Color(0x22FFFFFF)

        setContent {
            var text by remember { mutableStateOf("") }
            val focus = remember { FocusRequester() }
            val none = remember { MutableInteractionSource() }

            fun save() {
                val t = text.trim()
                if (t.isNotEmpty()) {
                    TodoStore.save(this, listOf(Todo(System.currentTimeMillis(), t, false)) + TodoStore.load(this))
                    TodoWidgetProvider.refresh(applicationContext)
                }
                finish()
            }

            LaunchedEffect(Unit) { focus.requestFocus() }

            Box(
                Modifier.fillMaxSize().background(Color(0x66000000))
                    .clickable(interactionSource = none, indication = null) { finish() },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(sheet)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .imePadding().navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Box(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                        Text(
                            "Cancel", color = p.accent, fontSize = 16.sp,
                            modifier = Modifier.align(Alignment.CenterStart).clickable { finish() }
                        )
                        Text(
                            "New To-Do", color = p.text, fontSize = 18.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                        Text(
                            "Save", fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            color = if (text.isBlank()) p.sub else p.accent,
                            modifier = Modifier.align(Alignment.CenterEnd).clickable { save() }
                        )
                    }
                    BasicTextField(
                        value = text, onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                            .clip(RoundedCornerShape(24.dp)).background(field)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        textStyle = TextStyle(color = p.text, fontSize = 17.sp),
                        cursorBrush = SolidColor(p.accent),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        decorationBox = { inner ->
                            if (text.isEmpty()) Text("New to-do", color = p.sub, fontSize = 17.sp)
                            inner()
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
