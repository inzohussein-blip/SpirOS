package com.spiros.app.ui.home

import android.app.ActivityManager
import android.content.Context
import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spiros.app.R
import com.spiros.app.engine.LabSession
import com.spiros.app.perf.AppProcesses
import com.spiros.app.perf.BackgroundFreezer
import com.spiros.app.remote.Engine
import com.spiros.app.security.SessionService
import com.spiros.app.ui.linux.distroName
import com.spiros.app.ui.theme.ToolColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Running(val icon: ImageVector, val color: Color, val title: Int, val detail: String, val open: () -> Unit)

private data class Memory(val usedFraction: Float, val used: String, val total: String, val spiros: String)

/**
 * "Running now": the Linux desktop, the private AI and the Lab VM while they run,
 * each with an Open button, one Freeze / Resume for all of them, and a single memory
 * bar (phone RAM, and what SpirOS's sessions use). Hidden when nothing runs.
 */
@Composable
fun RunningNow(onOpenLinux: () -> Unit, onOpenAi: () -> Unit, onOpenLab: () -> Unit) {
    val context = LocalContext.current
    val status by Engine.status.collectAsState()
    val labRunning by LabSession.running.collectAsState()
    val rows = buildList {
        if (status.desktopRunning) add(Running(Icons.Rounded.Computer, ToolColors.Linux, R.string.dock_linux, distroName(status.distro), onOpenLinux))
        if (status.aiActive) add(Running(Icons.Rounded.AutoAwesome, ToolColors.Ai, R.string.dock_ai, status.aiModel.substringBefore(".gguf"), onOpenAi))
        if (labRunning) add(Running(Icons.Rounded.Memory, ToolColors.Lab, R.string.dock_lab, stringResource(R.string.home_lab_detail), onOpenLab))
    }
    if (rows.isEmpty()) return

    // The notification's Freeze / Resume, reflected here right away.
    var frozen by remember { mutableStateOf(BackgroundFreezer.frozen || status.frozen) }
    LaunchedEffect(status.frozen) { frozen = BackgroundFreezer.frozen || status.frozen }
    val memory by produceState<Memory?>(null) {
        while (true) {
            value = withContext(Dispatchers.IO) { memory(context) }
            delay(3000)
        }
    }
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(scheme.surfaceContainer)
            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (frozen) scheme.outline else ToolColors.Shield))
            Text(
                stringResource(if (frozen) R.string.home_frozen else R.string.home_running_now),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            TextButton(onClick = {
                SessionService.toggleFreeze(context)
                frozen = !frozen
            }) {
                Icon(if (frozen) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(if (frozen) R.string.notif_resume else R.string.notif_freeze))
            }
        }
        rows.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(r.color.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(r.icon, null, tint = r.color, modifier = Modifier.size(22.dp)) }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(stringResource(r.title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    if (r.detail.isNotBlank()) {
                        Text(r.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                FilledIconButton(
                    onClick = r.open,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = scheme.primary),
                ) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.home_open)) }
            }
        }
        memory?.let { m ->
            val fraction by animateFloatAsState(m.usedFraction.coerceIn(0f, 1f), tween(600), label = "ram")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(scheme.onSurface.copy(alpha = 0.10f))) {
                    Box(
                        Modifier.fillMaxWidth(fraction).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(Brush.horizontalGradient(listOf(ToolColors.Browser, ToolColors.Vault))),
                    )
                }
                Text(
                    stringResource(R.string.home_ram, m.used, m.total, m.spiros),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

private fun memory(context: Context): Memory {
    val am = context.getSystemService(ActivityManager::class.java)
    val info = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
    val total = info.totalMem.coerceAtLeast(1)
    val used = total - info.availMem
    val spirosBytes = (AppProcesses.list().sumOf { it.rssKb } + Engine.status.value.memoryKb) * 1024
    return Memory(
        usedFraction = used.toFloat() / total,
        used = Formatter.formatShortFileSize(context, used),
        total = Formatter.formatShortFileSize(context, total),
        spiros = Formatter.formatShortFileSize(context, spirosBytes),
    )
}

/** A large tool card (Vault, Linux) with a live line of detail under its name. */
@Composable
fun BigTool(icon: ImageVector, label: String, detail: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(color, color.copy(red = color.red * 0.7f, green = color.green * 0.7f, blue = color.blue * 0.85f))))
            .clickable(onClick = onClick)
            .heightIn(min = 92.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(10.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            detail,
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A compact tool tile (Browser, Shield, AI, Lab): its colour on the icon only. */
@Composable
fun SmallTool(icon: ImageVector, label: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
