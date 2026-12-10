package com.abdullah.glasstodo

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Sync section for the Customize tab: API URL + token, and a "Sync now" button. */
@Composable
fun SyncSettings(onSynced: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var url by remember { mutableStateOf(TodoRepository.baseUrl(ctx)) }
    var token by remember { mutableStateOf(TodoRepository.token(ctx)) }
    var status by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sync", style = MaterialTheme.typography.titleSmall, color = scheme.primary)
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("API URL (https://…workers.dev)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text("Token") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                TodoRepository.saveConfig(ctx, url, token)
                if (!TodoRepository.isConfigured(ctx)) {
                    status = "الرابط لازم يبدأ بـ https:// والتوكن مش فاضي"
                } else {
                    status = "جاري المزامنة…"
                    TodoRepository.sync(ctx) { ok ->
                        status = if (ok) "اتزامن ✓" else "فشلت المزامنة، راجع الرابط والتوكن"
                        if (ok) onSynced()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = MaterialTheme.shapes.large,
        ) { Text("Save & sync now") }
        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}
