package com.abdullah.glasstodo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * id: UUID string (old numeric ids are kept as strings).
 * updatedAt / createdAt: epoch millis. deleted: tombstone so deletes can sync.
 */
data class Todo(
    val id: String,
    val text: String,
    val done: Boolean,
    val updatedAt: Long = 0L,
    val deleted: Boolean = false,
    val createdAt: Long = 0L,
    val dueDate: String? = null, // yyyy-MM-dd
    val tag: String = "",        // work | shopping | personal | groceries | ""
    val emoji: String = "",
    val time: String? = null,   // HH:mm, اختياري
)

/** الوقت المطلوب كـ epoch millis، أو null لو المهمة من غير وقت. */
fun Todo.dueMillis(): Long? {
    val t = time ?: return null
    val d = dueDate ?: java.time.LocalDate.now().toString()
    return runCatching {
        java.time.LocalDate.parse(d).atTime(java.time.LocalTime.parse(t))
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()
}
