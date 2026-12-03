package com.redstaterescue.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.redstaterescue.RescueViewModel
import com.redstaterescue.Stage
import com.redstaterescue.core.LockState
import com.redstaterescue.core.LogLevel
import com.redstaterescue.core.Severity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RescueScreen(
    vm: RescueViewModel,
    onScan: () -> Unit,
    onUnlockConfirm: (onConfirmed: () -> Unit) -> Unit,
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val logLines by vm.log.lines.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Red State Rescue") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(ui.stage, ui.device, ui.error, onScan)

            ui.diagnosis?.let { DiagnosisCard(it) }

            if (ui.stage == Stage.CONNECTED || ui.stage == Stage.DIAGNOSED || ui.stage == Stage.WORKING) {
                ActionRow(
                    working = ui.stage == Stage.WORKING,
                    isUnisoc = ui.device?.platform == com.redstaterescue.core.Platform.UNISOC,
                    onDiagnose = vm::diagnose,
                    onUnlock = { onUnlockConfirm { vm.unlockUnisoc() } },
                )
            }

            Text(
                "Günlük",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
            LogPane(
                lines = logLines.map { vm.log.render(it) to it.level },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun StatusCard(
    stage: Stage,
    device: com.redstaterescue.core.DeviceInfo?,
    error: String?,
    onScan: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (stage) {
                Stage.IDLE -> {
                    Text("Cihaz bağlı değil", fontWeight = FontWeight.Bold)
                    Text(
                        "Kurtarılacak MediaTek/UNISOC cihazı KAPAT, ses tuşlarına basılı tutup OTG kablosuyla tak.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onScan) { Text("Cihazı Tara / Bağlan") }
                }
                Stage.CONNECTING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp))
                    Text("Bağlanılıyor…")
                }
                Stage.ERROR -> {
                    Text("Hata", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    Text(error ?: "Bilinmeyen hata")
                    Button(onClick = onScan) { Text("Tekrar Dene") }
                }
                else -> device?.let { DeviceSummary(it) }
            }
        }
    }
}

@Composable
private fun DeviceSummary(d: com.redstaterescue.core.DeviceInfo) {
    Text("${d.platform} • ${d.bootMode}", fontWeight = FontWeight.Bold)
    d.chipName?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
    Text(
        "VID:PID 0x%04X:0x%04X".format(d.vendorId, d.productId),
        style = MaterialTheme.typography.bodySmall,
    )
    if (d.secureBoot != null) {
        Text(
            "SBC=${d.secureBoot}  SLA=${d.slaEnabled}  DAA=${d.daaEnabled}",
            style = MaterialTheme.typography.bodySmall,
            color = if (d.needsAuth) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun DiagnosisCard(diag: com.redstaterescue.core.Diagnosis) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Teşhis", fontWeight = FontWeight.Bold)
                LockBadge(diag.lockState)
            }
            Text(diag.primaryCause, style = MaterialTheme.typography.bodyMedium)
            diag.findings.forEach { f ->
                Divider(color = Color(0x22FFFFFF))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dot = when (f.severity) {
                        Severity.BLOCKER -> MaterialTheme.colorScheme.error
                        Severity.PROBLEM -> MaterialTheme.colorScheme.primary
                        Severity.INFO -> MaterialTheme.colorScheme.secondary
                    }
                    Text("● ", color = dot)
                    Column {
                        Text(f.title, fontWeight = FontWeight.SemiBold)
                        Text(f.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun LockBadge(state: LockState) {
    val (label, color) = when (state) {
        LockState.LOCKED -> "KİLİTLİ" to MaterialTheme.colorScheme.error
        LockState.UNLOCKED -> "AÇIK" to MaterialTheme.colorScheme.secondary
        LockState.UNKNOWN -> "?" to Color.Gray
    }
    Text(
        label,
        color = color,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun ActionRow(
    working: Boolean,
    isUnisoc: Boolean,
    onDiagnose: () -> Unit,
    onUnlock: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onDiagnose, enabled = !working, modifier = Modifier.fillMaxWidth()) {
            Text("Sorunu Teşhis Et")
        }
        if (isUnisoc) {
            OutlinedButton(
                onClick = onUnlock,
                enabled = !working,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) { Text("Bootloader Aç (VERİLER SİLİNİR)") }
        }
        if (working) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.padding(end = 12.dp))
                Text("İşlem sürüyor…")
            }
        }
    }
}

@Composable
private fun LogPane(lines: List<Pair<String, LogLevel>>, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
    }
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0A0D)),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            items(lines) { (text, level) ->
                Text(
                    text,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = when (level) {
                        LogLevel.OK -> Color(0xFF00C896)
                        LogLevel.WARN -> Color(0xFFFFC107)
                        LogLevel.ERR -> Color(0xFFFF6E6E)
                        LogLevel.INFO -> Color(0xFFBBBBBB)
                    },
                    modifier = Modifier.wrapContentHeight(),
                )
            }
        }
    }
}
