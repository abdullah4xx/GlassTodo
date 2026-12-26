package com.abdullah.glasstodo

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * شاشة مقارنة للتصحيح البصري: المربع المرجع (٣٠dp) جانب كل دايرة، والتلاتة بمقاسات
 * مختلفة عشان يتختار بالعين. الشاشة دي إثبات بس، مش جزء من التطبيق، وكل حاجة بمقاسها
 * الحقيقي من غير أي تكبير أو تصغير.
 */
@Composable
fun OpticsProof(onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val base = 30.dp
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "المقاس الحقيقي على الشاشة، من غير تكبير",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                "الاختيار: تلات مقاسات جانب المربع ٣٠dp",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SquareRef(base, "30")
                RingProof(base * 1.02f, "30.6", "+2%")
                RingProof(base * 1.06f, "31.8", "+6%")
                RingProof(base * 1.111f, "33.3", "+11.1%")
            }
            Spacer(Modifier.height(34.dp))
            Text(
                "اللي بيشحن دلوقتي: ٢٪ بس",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RingProof(base, "30", "بدون تصحيح")
                RingProof(base * 1.02f, "30.6", "بعد التصحيح")
            }
            Spacer(Modifier.height(26.dp))
            Text(
                "كل دايرة جانبها نفس المربع ٣٠dp، والفرق في القُطر بس. العلامة جوه كل دايرة ١٦dp واترفعت نص dp زي الأصل.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = scheme.outline,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** المربع المرجع: نفس مقاس الدايرة الأصلية ٣٠dp، بحدّ ١٫٥dp زيها بالظبط. */
@Composable
private fun SquareRef(size: Dp, label: String) {
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).border(1.5.dp, scheme.outline))
        Spacer(Modifier.height(10.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = scheme.onSurface)
        Text("مربع", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = scheme.outline)
    }
}

/** دايرة بالتصحيح: نفس الحدّ ونفس العلامة، القُطر بس هو اللي بيتغيّر. */
@Composable
private fun RingProof(size: Dp, label: String, percent: String) {
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(size).clip(CircleShape).border(1.5.dp, scheme.secondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Check, null, Modifier.size(16.dp).opticalLift(), tint = scheme.secondary)
        }
        Spacer(Modifier.height(10.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = scheme.onSurface)
        Text(percent, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = scheme.outline)
    }
}
