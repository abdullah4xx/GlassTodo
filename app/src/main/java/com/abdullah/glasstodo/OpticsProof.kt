package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * شاشة مقارنة للتصحيح البصري: نفس العنصر مرتين بنفس المقاس، الأول بالقياس العادي
 * والتاني بعد التصحيح. دي شاشة إثبات بس، مش جزء من التطبيق.
 */
@Composable
fun OpticsProof(onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // بالقياس العادي
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape)
                            .border(1.5.dp, scheme.secondary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = scheme.secondary)
                    }
                    TText("بدون تصحيح", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                }
                // بعد التصحيح
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(30.dp * Optics.ROUND_VS_SQUARE).clip(CircleShape)
                            .border(1.5.dp, scheme.secondary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(16.dp).opticalLift(), tint = scheme.secondary)
                    }
                    TText("بعد التصحيح", style = MaterialTheme.typography.labelMedium, color = scheme.onSurface)
                }
            }
            Spacer(Modifier.height(28.dp))
            TText(
                "نفس المقاس بالظبط: الدايرة اتكبّرت ٢٪ والعلامة اترفعت نص dp",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = scheme.outline,
                textAlign = TextAlign.Center,
            )
        }
    }
}
