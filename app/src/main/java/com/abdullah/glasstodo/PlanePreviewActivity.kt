package com.abdullah.glasstodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * معاينة شكل الطيّارات التلاتة (في الطريق، نجحت، فشلت) بالحجم اللي بيظهروا بيه
 * في سطر المزامنة، عشان الشكل يتشاف من غير ما نستنى مزامنة حقيقية.
 */
class PlanePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppTheme(ThemeType.GLASS) { PlanePreview() } }
    }
}

@Composable
private fun PlanePreview() {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().background(scheme.surface).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("sync planes", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        PreviewRow("in flight", listOf(SyncStatus.Flight.Flying, SyncStatus.Flight.Flying, SyncStatus.Flight.Flying), 0)
        PreviewRow("all sent", listOf(SyncStatus.Flight.Ok, SyncStatus.Flight.Ok, SyncStatus.Flight.Ok), 0)
        PreviewRow("one failed", listOf(SyncStatus.Flight.Ok, SyncStatus.Flight.Fail, SyncStatus.Flight.Ok), 1)
        Text("1 failed to send", style = MaterialTheme.typography.labelSmall, color = GtColors.overdue)
        Text("١ مابعتوش", style = MaterialTheme.typography.labelSmall, color = GtColors.overdue)
    }
}

@Composable
private fun PreviewRow(label: String, flights: List<SyncStatus.Flight>, failed: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.padding(end = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        SyncPlanes(flights, failed, Modifier.fillMaxWidth(0.6f))
    }
}
