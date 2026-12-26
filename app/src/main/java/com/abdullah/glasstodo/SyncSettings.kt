package com.abdullah.glasstodo

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Sync section for the Customize tab: Worker URL + token, a connection test, and "Save & sync now". */
@Composable
fun SyncSettings(onSynced: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var url by remember { mutableStateOf(TodoRepository.baseUrl(ctx)) }
    var token by remember { mutableStateOf(TodoRepository.token(ctx)) }
    var showToken by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    /** بينضّف الرابط في الخانة نفسها ويرجع الجاهز، أو null مع سبب واضح لو مرفوض. */
    fun acceptUrl(): String? {
        val check = SyncUrl.normalize(url)
        if (check is UrlCheck.Bad) {
            message = Str.of(R.string.err_sync_bad_url, check.reason.text(check.detail))
            return null
        }
        val base = (check as UrlCheck.Ok).base
        url = base
        return base
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; message = "" },
            label = { Text(stringResource(R.string.sync_url_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it; message = "" },
            label = { Text(stringResource(R.string.sync_token_label)) },
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            trailingIcon = {
                IconButton(onClick = { showToken = !showToken }) {
                    Icon(
                        imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showToken) stringResource(R.string.sync_hide_token) else stringResource(R.string.sync_show_token),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    val base = acceptUrl()
                    if (base != null) {
                        busy = true
                        message = ctx.getString(R.string.sync_testing, SyncUrl.endpoint(base))
                        TodoRepository.testConnection(ctx, base, token) { result ->
                            busy = false
                            message = ctx.getString(R.string.sync_result, SyncUrl.endpoint(base), result.text())
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.sync_test)) }
            Button(
                onClick = {
                    val base = acceptUrl()
                    if (base != null) {
                        when (val saved = TodoRepository.saveConfig(ctx, base, token)) {
                            is UrlCheck.Bad -> message = Str.of(R.string.err_sync_bad_url, saved.reason.text(saved.detail))
                            is UrlCheck.Ok -> {
                                busy = true
                                message = ctx.getString(R.string.sync_in_progress)
                                TodoRepository.sync(ctx) { ok ->
                                    busy = false
                                    message = if (ok) ctx.getString(R.string.sync_ok) else (TodoRepository.status.error ?: ctx.getString(R.string.sync_failed))
                                    if (ok) onSynced()
                                }
                            }
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.large,
            ) { Text(stringResource(R.string.sync_save_now)) }
        }
        if (message.isNotEmpty()) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}
