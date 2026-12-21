package com.abdullah.glasstodo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * أول تشغيل: ترحيب قبل الدخول، وبعده أربع خطوات قصيرة.
 *
 * الخطوات بتحصل على الشاشة الحقيقية: الأولى بتعمل مهمة فعلية، والتانية والتالتة بيفسّروا
 * شريط الأسبوع والتصنيفات وهم في مكانهم، والرابعة عرض الودجت. الإشعارات بتتطلب بعد أول
 * مهمة بس، ومفيش خطوة من غير "تخطي" ظاهر.
 */
object Onboarding {
    private const val PREFS = "onboarding"
    private const val STEP = "step"
    private const val WELCOME = "welcome_seen"
    private const val NOTIF_ASKED = "notif_asked"

    const val DONE = 5

    fun step(c: Context) = c.getSharedPreferences(PREFS, 0).getInt(STEP, 0)
    fun setStep(c: Context, v: Int) = c.getSharedPreferences(PREFS, 0).edit().putInt(STEP, v).apply()
    fun welcomeSeen(c: Context) = c.getSharedPreferences(PREFS, 0).getBoolean(WELCOME, false)
    fun markWelcome(c: Context) = c.getSharedPreferences(PREFS, 0).edit().putBoolean(WELCOME, true).apply()
    fun notifAsked(c: Context) = c.getSharedPreferences(PREFS, 0).getBoolean(NOTIF_ASKED, false)
    fun markNotifAsked(c: Context) = c.getSharedPreferences(PREFS, 0).edit().putBoolean(NOTIF_ASKED, true).apply()

    /** بيطلب من اللانشر يحط الودجت على الهوم شاشة، والنظام بيعرض الطلب بنفسه. */
    fun requestWidget(c: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val mgr = AppWidgetManager.getInstance(c)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(c, TodoWidgetProvider::class.java)
        val ok = PendingIntent.getActivity(
            c, 7, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        mgr.requestPinAppWidget(provider, null, ok)
    }.getOrDefault(false)
}

/** الشاشة اللي قبل الدخول: اسم التطبيق، سطر واحد، وبابين. */
@Composable
fun WelcomeScreen(onSignIn: () -> Unit, onCreateAccount: () -> Unit, onWeb: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(scheme.background).padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Check, null, Modifier.size(34.dp), tint = scheme.onSurface)
        }
        Spacer(Modifier.height(22.dp))
        Text("GlassTodo", style = MaterialTheme.typography.headlineMedium, color = scheme.onBackground)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.welcome_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(36.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                .background(scheme.primary).tapScale(onSignIn),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.welcome_sign_in), style = MaterialTheme.typography.titleMedium, color = scheme.onPrimary) }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceContainerHigh).tapScale(onCreateAccount),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.welcome_create_account), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface) }
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(R.string.welcome_web),
            Modifier.tapScale(onWeb).padding(6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.outline,
        )
    }
}

/** شريط التقدّم: أربع نقط، والحالية أعرض. */
@Composable
fun OnboardDots(index: Int) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(4) { i ->
            Box(
                Modifier
                    .size(width = if (i == index) 18.dp else 6.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(if (i == index) scheme.onSurface else scheme.outlineVariant),
            )
        }
    }
}

/** البطاقة اللي بتشرح خطوة، وبتتحط على الشاشة الحقيقية تحت الحاجة اللي بتتكلم عنها. */
@Composable
fun OnboardTip(index: Int, title: String, body: String, nextLabel: String, onNext: () -> Unit, onSkip: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OnboardDots(index)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.onb_skip), Modifier.tapScale(onSkip).padding(4.dp), style = MaterialTheme.typography.labelMedium, color = scheme.outline)
        }
        Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Text(body, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Box(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
                .background(scheme.secondaryContainer).tapScale(onNext),
            contentAlignment = Alignment.Center,
        ) { Text(nextLabel, style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer) }
    }
}

/** آخر خطوة: عرض الودجت، مع طريقة يدوية لو اللانشر مفتحش الطلب بنفسه. */
@Composable
fun WidgetOfferCard(onAdd: () -> Unit, onNotNow: () -> Unit, onSkip: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainerLow).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OnboardDots(3)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.onb_skip), Modifier.tapScale(onSkip).padding(4.dp), style = MaterialTheme.typography.labelMedium, color = scheme.outline)
        }
        Text(stringResource(R.string.onb_widget_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            stringResource(R.string.onb_widget_body),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                .background(scheme.secondaryContainer).tapScale(onAdd),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.onb_widget_add), style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer) }
        Text(
            stringResource(R.string.onb_not_now),
            Modifier.fillMaxWidth().tapScale(onNotNow).padding(6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.outline,
            textAlign = TextAlign.Center,
        )
    }
}

/** طلب الإشعارات: بعد أول مهمة بس، ومش خطوة من الخطوات. */
@Composable
fun NotificationAskCard(onEnable: () -> Unit, onNotNow: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.onb_notif_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Text(
            stringResource(R.string.onb_notif_body),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(scheme.secondaryContainer).tapScale(onEnable),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.onb_turn_on), style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer) }
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerHigh).tapScale(onNotNow),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.onb_not_now), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface) }
        }
    }
}
