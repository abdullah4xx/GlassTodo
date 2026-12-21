package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.Icons
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.net.Uri

/**
 * شاشة البداية: أول ما حد يثبت التطبيق بيدخل باسم المستخدم وكلمة السر بس.
 * رابط السيرفر مدمج في التطبيق (TodoRepository.DEFAULT_BASE)، فمفيش عنوان يتلصق.
 * الحساب بيتعمل من صفحة الويب، والبيانات بتتخزن على الجهاز بعد أول دخول.
 */
@Composable
fun SignInScreen(onSignedIn: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // الاسم بيتفتح مكتوب من آخر دخول، وكلمة السر بتفضل محفوظة ومخفية
    val savedUser = remember { TodoRepository.savedUser(ctx) }
    val savedPassword = remember { TodoRepository.savedPassword(ctx) }
    var username by remember { mutableStateOf(savedUser) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var revealed by remember { mutableStateOf(false) }
    val hasSaved = savedPassword.isNotBlank() && savedUser.isNotBlank()
    val canFingerprint = remember { hasSaved && Biometrics.available(ctx) }

    fun reveal() {
        if (!hasSaved) return
        val act = ctx as? android.app.Activity
        if (act == null) { message = ctx.getString(R.string.signin_fp_none); return }
        Biometrics.ask(
            act,
            ctx.getString(R.string.signin_fp_title),
            ctx.getString(R.string.signin_fp_sub),
            ctx.getString(R.string.signin_fp_cancel),
            onSuccess = {
                password = savedPassword
                revealed = true
                message = ""
            },
            onFail = { reason ->
                revealed = false
                message = when (reason) {
                    "no_biometric" -> ctx.getString(R.string.signin_fp_none)
                    "unavailable" -> ctx.getString(R.string.signin_fp_unavailable)
                    "lockout" -> ctx.getString(R.string.signin_fp_lockout)
                    "cancelled" -> ctx.getString(R.string.signin_fp_cancelled)
                    else -> ctx.getString(R.string.signin_fp_failed)
                }
            },
        )
    }

    fun submit() {
        if (busy) return
        busy = true
        message = ""
        TodoRepository.signIn(ctx.applicationContext, username, password) { result ->
            busy = false
            when (result) {
                is SignInResult.Ok -> {
                    password = ""
                    onSignedIn()
                }
                is SignInResult.Wrong -> message = result.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background)
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "GlassTodo",
            style = MaterialTheme.typography.headlineMedium,
            color = scheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.sign_in_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { username = it; message = "" },
            label = { Text(stringResource(R.string.sign_in_username)) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; message = "" },
            label = { Text(stringResource(R.string.sign_in_password)) },
            singleLine = true,
            enabled = !busy,
            visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canFingerprint) {
                        IconButton(onClick = { if (revealed) { revealed = false; password = "" } else reveal() }) {
                            Icon(
                                Icons.Outlined.Fingerprint,
                                stringResource(R.string.signin_use_fingerprint),
                                Modifier.size(22.dp),
                                tint = if (revealed) scheme.primary else scheme.onSurfaceVariant,
                            )
                        }
                    }
                    // العين: الطريق العادي لما مفيش بصمة أو المستخدم مش عايزها
                    IconButton(onClick = {
                        if (revealed) { revealed = false } else {
                            if (password.isEmpty() && hasSaved) password = savedPassword
                            revealed = true
                        }
                    }) {
                        Icon(
                            if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            stringResource(if (revealed) R.string.signin_hide_password else R.string.signin_show_password),
                            Modifier.size(22.dp),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
            },
        )
        Spacer(Modifier.height(20.dp))

        Button(
            onClick = { submit() },
            enabled = !busy && username.isNotBlank() && password.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = MaterialTheme.shapes.large,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = scheme.onPrimary,
                )
            } else {
                Text(stringResource(R.string.sign_in_action))
            }
        }

        if (message.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(28.dp))
        TextButton(
            onClick = {
                runCatching {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(TodoRepository.DEFAULT_BASE))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
        ) {
            Text(stringResource(R.string.signin_no_account), style = MaterialTheme.typography.bodySmall)
        }
    }
}
