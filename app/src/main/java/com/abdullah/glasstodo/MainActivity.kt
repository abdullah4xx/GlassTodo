package com.abdullah.glasstodo

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TodoScreen() }
    }

    private fun refreshWidget() {
        TodoWidgetProvider.refresh(applicationContext)
    }

    @Composable
    fun TodoScreen() {
        val ctx: Context = this
        var items by remember { mutableStateOf(TodoStore.load(ctx)) }
        var theme by remember { mutableStateOf(TodoStore.theme(ctx)) }
        var opacity by remember { mutableStateOf(TodoStore.opacity(ctx)) }
        var notesBmp by remember { mutableStateOf<Bitmap?>(null) }
        var icon by remember { mutableStateOf(IconSwitcher.current(ctx)) }
        var input by remember { mutableStateOf("") }
        val p = paletteOf(theme)

        fun commit(list: List<Todo>) {
            items = list; TodoStore.save(ctx, list); refreshWidget()
        }
        fun add() {
            val t = input.trim()
            if (t.isNotEmpty()) {
                commit(listOf(Todo(System.currentTimeMillis(), t, false)) + items)
                input = ""
            }
        }

        Column(
            Modifier.fillMaxSize().background(p.bg)
                .statusBarsPadding().navigationBarsPadding().padding(16.dp)
        ) {
            Text("${items.count { !it.done }} TO-DOS", color = p.sub, fontSize = 14.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(12.dp))

            // اختيار الثيم
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeType.values().forEach { t ->
                    val sel = t == theme
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) p.accent else p.card)
                            .border(1.dp, p.border, RoundedCornerShape(50))
                            .clickable {
                                theme = t; TodoStore.setTheme(ctx, t); refreshWidget()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            t.label, fontSize = 12.sp,
                            color = if (sel) (if (theme == ThemeType.GLASS) Color.Black else Color.White) else p.text
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("APP ICON", color = p.sub, fontSize = 12.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconStyle.values().forEach { st ->
                    val sel = st == icon
                    Image(
                        painter = painterResource(st.preview),
                        contentDescription = st.label,
                        modifier = Modifier.size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(if (sel) 2.dp else 1.dp, if (sel) p.accent else p.border, RoundedCornerShape(16.dp))
                            .clickable {
                                icon = st; IconSwitcher.set(ctx, st)
                            }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(p.card)
                        .border(1.dp, p.border, RoundedCornerShape(50))
                        .clickable {
                            val pkg = NotesIcon.findPackage(ctx)
                            val bmp = pkg?.let { NotesIcon.loadBitmap(ctx, it) }
                            if (bmp == null) {
                                Toast.makeText(ctx, "مش لاقي تطبيق النوتس", Toast.LENGTH_SHORT).show()
                            } else {
                                notesBmp = bmp
                                if (!NotesIcon.pinShortcut(ctx, bmp))
                                    Toast.makeText(ctx, "اللانشر مش بيدعم إضافة شورتكات", Toast.LENGTH_LONG).show()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text("Use Notes app icon", color = p.text, fontSize = 12.sp) }
                notesBmp?.let {
                    Spacer(Modifier.width(12.dp))
                    Image(it.asImageBitmap(), null, Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            val effOpacity = opacity ?: p.widgetOpacityPct()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("WIDGET TRANSPARENCY", color = p.sub, fontSize = 12.sp, letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f))
                Text("${100 - effOpacity}%", color = p.text, fontSize = 13.sp)
                if (opacity != null) {
                    Text(
                        "  Reset", color = p.accent, fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            opacity = null; TodoStore.setOpacity(ctx, null); refreshWidget()
                        }
                    )
                }
            }
            Slider(
                value = (100 - effOpacity) / 100f,
                onValueChange = {
                    val o = ((1f - it) * 100).roundToInt()
                    opacity = o; TodoStore.setOpacity(ctx, o)
                },
                onValueChangeFinished = { refreshWidget() },
                colors = SliderDefaults.colors(
                    thumbColor = p.accent,
                    activeTrackColor = p.accent,
                    inactiveTrackColor = p.border
                )
            )
            Spacer(Modifier.height(16.dp))

            // إضافة مهمة
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(p.card).border(1.dp, p.border, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    textStyle = TextStyle(color = p.text, fontSize = 16.sp),
                    cursorBrush = SolidColor(p.accent),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text("مهمة جديدة...", color = p.sub, fontSize = 16.sp)
                        inner()
                    }
                )
                IconButton(onClick = { add() }) {
                    Icon(Icons.Filled.Add, null, tint = p.accent)
                }
            }
            Spacer(Modifier.height(16.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { todo ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .background(p.card).border(1.dp, p.border, RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(24.dp).clip(CircleShape)
                                .background(if (todo.done) p.accent else Color.Transparent)
                                .border(BorderStroke(1.5.dp, if (todo.done) p.accent else p.sub), CircleShape)
                                .clickable {
                                    commit(items.map { if (it.id == todo.id) it.copy(done = !it.done) else it })
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (todo.done) Icon(Icons.Filled.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            todo.text, modifier = Modifier.weight(1f),
                            color = if (todo.done) p.sub else p.text, fontSize = 16.sp,
                            textDecoration = if (todo.done) TextDecoration.LineThrough else null
                        )
                        IconButton(onClick = { commit(items.filter { it.id != todo.id }) }) {
                            Icon(Icons.Filled.Close, null, tint = p.sub)
                        }
                    }
                }
            }
        }
    }
}
