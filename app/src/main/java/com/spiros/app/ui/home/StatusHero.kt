package com.spiros.app.ui.home

import androidx.compose.animation.animateContentSize
import com.spiros.app.ui.theme.SpirMint
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.spiros.app.R
import com.spiros.app.SpirApp
import com.spiros.app.remote.Engine
import com.spiros.app.remote.EngineInstaller
import com.spiros.app.ui.ScreenSecurity
import com.spiros.app.ui.common.TaskCard
import com.spiros.app.ui.linux.distroName

/** One protection SpirOS can check, with where to fix it. */
private data class Check(val ok: Boolean, val fix: Int, val action: () -> Unit)

/**
 * One protection ring at the top of Home: a segment per protection (green on, red
 * missing), "n/5" in the middle, and the single most useful fix beside it. It replaces
 * the old status card, the status chips and the security gauge, which said the same
 * thing three times. Everything is checked locally.
 */
@Composable
fun StatusHero(
    shieldOn: Boolean,
    spaceReady: Boolean,
    onOpenShield: () -> Unit,
    onOpenSpace: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val vault = (context.applicationContext as SpirApp).vault
    val checks = listOf(
        Check(shieldOn, R.string.hero_fix_shield, onOpenShield),
        Check(vault.isLockEnabled, R.string.hero_fix_lock, onOpenSettings),
        Check(!ScreenSecurity.screenshotsAllowed(context), R.string.hero_fix_screens, onOpenSettings),
        Check(spaceReady, R.string.hero_fix_space, onOpenSpace),
        Check(vault.hasPanicPin, R.string.hero_fix_panic, onOpenSettings),
    )
    val missing = checks.filterNot { it.ok }
    val good = missing.isEmpty()
    val scheme = MaterialTheme.colorScheme
    val accent = if (good) SpirMint else scheme.primary
    val track = scheme.onSurface.copy(alpha = 0.12f)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.20f), scheme.surface.copy(alpha = 0.7f))))
            .border(1.dp, Brush.linearGradient(listOf(accent.copy(alpha = 0.7f), accent.copy(alpha = 0.08f))), RoundedCornerShape(24.dp))
            .padding(14.dp)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
            val error = scheme.error
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 8.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                val gap = 8f
                val sweep = 360f / checks.size - gap
                checks.forEachIndexed { i, c ->
                    drawArc(
                        color = if (c.ok) SpirMint else error,
                        startAngle = -90f + gap / 2 + i * (sweep + gap),
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arc,
                        style = Stroke(stroke, cap = StrokeCap.Butt),
                    )
                }
                if (checks.isEmpty()) drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            }
            Text(
                "${checks.size - missing.size}/${checks.size}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(if (good) R.string.hero_protected else R.string.hero_attention, missing.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.hero_score, checks.size - missing.size, checks.size),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            missing.firstOrNull()?.let { next ->
                Button(
                    onClick = next.action,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.padding(top = 6.dp).heightIn(min = 36.dp),
                ) {
                    Icon(Icons.Rounded.GppMaybe, null, modifier = Modifier.size(16.dp))
                    Text(stringResource(next.fix), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

/**
 * A small bar while something downloads or installs in the background (Linux system,
 * AI model, the engine itself); tapping it opens the task center.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskPill() {
    val status by Engine.status.collectAsState()
    val installer by EngineInstaller.state.collectAsState()
    val task = status.task?.takeIf { it.active || it.error != null }
    val engineBusy = installer is EngineInstaller.State.Downloading ||
        installer is EngineInstaller.State.Verifying || installer is EngineInstaller.State.Installing
    if (task == null && !engineBusy) return
    var open by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.secondaryContainer)
            .clickable { open = true }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (task?.active == true || engineBusy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Rounded.CloudDownload, null, tint = scheme.error)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(stringResource(R.string.tasks_title), style = MaterialTheme.typography.labelLarge)
            val line = when {
                task != null && task.active ->
                    taskTitle(task) + if (task.total > 0) " · ${(task.fraction * 100).toInt()}%" else ""
                task != null -> stringResource(R.string.tasks_needs_attention)
                else -> stringResource(R.string.engine_installing)
            }
            Text(line, style = MaterialTheme.typography.bodySmall, color = scheme.onSecondaryContainer)
            if (task?.active == true && task.total > 0) {
                LinearProgressIndicator(progress = { task.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.tasks_title), style = MaterialTheme.typography.titleLarge)
                if (task != null) TaskCard(task, title = taskTitle(task))
                if (engineBusy) {
                    Text(stringResource(R.string.engine_installing), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun taskTitle(task: Engine.Task) = when (task.kind) {
    "linux" -> stringResource(R.string.task_installing, distroName(task.name))
    "addon", "mt5" -> addonTaskTitle(task)
    "apt" -> storeTaskTitle(task)
    else -> stringResource(R.string.ai_downloading_model, task.name.substringBefore(".gguf"))
}

/** "Installing VLC", "Removing GIMP", "Updating Linux apps" for app store tasks. */
@Composable
fun storeTaskTitle(task: Engine.Task): String {
    val action = task.name.substringBefore(' ')
    val what = task.name.substringAfter(' ', "").substringBefore(' ')
    return when (action) {
        "remove" -> stringResource(R.string.store_removing, what)
        "upgrade" -> stringResource(R.string.store_updating_all)
        else -> stringResource(R.string.store_installing, what)
    }
}

@Composable
fun addonTaskTitle(task: Engine.Task) =
    stringResource(R.string.addon_installing, if (task.name == "mt4") "MetaTrader 4" else "MetaTrader 5")
