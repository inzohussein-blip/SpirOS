package com.spiros.app.ui.home

import android.os.UserHandle
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spiros.app.R
import com.spiros.app.ui.space.findActivityOrNull
import com.spiros.app.remote.Engine
import com.spiros.app.shield.ShieldSettings
import com.spiros.app.shield.ShieldVpnService
import com.spiros.app.space.SpaceManager
import com.spiros.app.space.SpaceOwner
import com.spiros.app.ui.theme.LocalElegant
import com.spiros.app.ui.theme.ToolColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Date

private data class Tool(val icon: ImageVector, @StringRes val label: Int, val color: Color, val onClick: () -> Unit)

private data class Desktop(val user: UserHandle?, val apps: List<SpaceManager.App>)

/**
 * The SpirOS "second interface", most important first: one protection ring, what is
 * running now, the isolated space's apps, then the tools (Vault and Linux large, the
 * rest compact) and Linux programs. Panic is in the bottom bar.
 */
@Composable
fun HomeScreen(
    onOpenVault: () -> Unit,
    onOpenSpace: () -> Unit,
    onOpenLab: () -> Unit,
    onOpenLinux: () -> Unit,
    onOpenStore: () -> Unit = {},
    onOpenAi: () -> Unit,
    onOpenShield: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenSettings: () -> Unit,
    onLock: () -> Unit,
) {
    val context = LocalContext.current
    val space = remember { SpaceManager(context) }
    var refresh by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    val desktop by produceState<Desktop?>(null, refresh) {
        value = withContext(Dispatchers.IO) {
            val user = space.spaceUser()
            val apps = if (user != null && !space.isPaused(user)) {
                runCatching { space.spaceApps(user) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            Desktop(user, apps)
        }
    }
    val now by produceState(Date()) {
        while (true) {
            value = Date()
            delay(60_000 - System.currentTimeMillis() % 60_000)
        }
    }
    val shieldPhone by ShieldVpnService.running.collectAsState()
    val storeInstalled by com.spiros.app.remote.LinuxStore.installed.collectAsState()
    LaunchedEffect(Unit) {
        com.spiros.app.remote.LinuxStore.load(context)
        com.spiros.app.remote.LinuxStore.refreshPublished()
    }
    val published by com.spiros.app.remote.LinuxStore.published.collectAsState()
    val engineStatus by Engine.status.collectAsState()
    val addonUpdates = com.spiros.app.remote.LinuxStore.addonUpdates(engineStatus, published)
    val shieldSpace = remember(refresh) { ShieldSettings.spaceShield(context) }

    // Settings is in the bottom bar and the space has its own section, so only these remain.
    val smallTools = listOf(
        Tool(Icons.Rounded.Public, R.string.dock_browser, ToolColors.Browser, onOpenBrowser),
        Tool(Icons.Rounded.Shield, R.string.section_shield, ToolColors.Shield, onOpenShield),
        Tool(Icons.Rounded.AutoAwesome, R.string.dock_ai, ToolColors.Ai, onOpenAi),
        Tool(Icons.Rounded.Memory, R.string.dock_lab, ToolColors.Lab, onOpenLab),
    )
    // Files in the vault and their size, for the Vault card.
    val vaultInfo by produceState<Pair<Int, String>?>(null, refresh) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val items = (context.applicationContext as com.spiros.app.SpirApp).vault.files.list()
                items.size to android.text.format.Formatter.formatShortFileSize(context, items.sumOf { it.size })
            }.getOrNull()
        }
    }

    fun launch(app: SpaceManager.App, user: UserHandle) {
        if (!space.launch(app, user)) {
            val activity = context.findActivityOrNull()
            if (activity == null || !space.sendDirect(activity, SpaceOwner.CMD_LAUNCH, listOf(app.packageName))) {
                space.command(SpaceOwner.CMD_LAUNCH, listOf(app.packageName))?.let { runCatching { context.startActivity(it) } }
            }
        }
    }

    val elegant = LocalElegant.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        Modifier
            .fillMaxSize()
            .background(
                if (elegant) {
                    Brush.verticalGradient(listOf(scheme.primaryContainer.copy(alpha = 0.55f), scheme.background, scheme.background))
                } else {
                    Brush.verticalGradient(listOf(scheme.background, scheme.background))
                },
            ),
        color = Color.Transparent,
        contentColor = scheme.onBackground,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            fullWidth {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            DateFormat.getTimeFormat(context).format(now),
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Light,
                        )
                        Text(
                            DateFormat.format("EEEE, d MMMM", now).toString(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        )
                    }
                    // Panic now lives in the middle of the bottom bar, under the thumb.
                    RoundIcon(Icons.Rounded.Lock, stringResource(R.string.settings_lock_now), onLock)
                }
            }

            // 1. One protection ring with the single most useful fix.
            fullWidth {
                StatusHero(
                    shieldOn = shieldPhone || shieldSpace,
                    spaceReady = desktop?.user != null,
                    onOpenShield = onOpenShield,
                    onOpenSpace = onOpenSpace,
                    onOpenSettings = onOpenSettings,
                )
            }
            // Downloads and installs running in the background.
            fullWidth { TaskPill() }
            // 2. Linux, AI and the Lab while they run: open, freeze, memory.
            fullWidth { RunningNow(onOpenLinux, onOpenAi, onOpenLab) }

            // 3. The isolated space's apps: the heart of SpirOS, right under the status.
            fullWidth {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    SectionTitle(stringResource(R.string.home_space_apps), Modifier.weight(1f))
                    if (desktop?.user != null) {
                        TextButton(onClick = onOpenSpace) { Text(stringResource(R.string.home_all)) }
                    }
                }
            }
            val d = desktop
            when {
                d == null -> Unit
                d.user == null -> fullWidth { NoSpaceCard(onOpenSpace) }
                d.apps.isEmpty() -> fullWidth {
                    Text(
                        stringResource(R.string.home_space_empty),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSpace).padding(24.dp),
                    )
                }
                else -> {
                    // Search only when there are enough apps to need it.
                    if (d.apps.size > 12) {
                        fullWidth {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                placeholder = { Text(stringResource(R.string.home_search)) },
                                shape = RoundedCornerShape(28.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f),
                                    focusedContainerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f),
                                    unfocusedBorderColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    val shown = d.apps.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
                    items(shown, key = { it.packageName }) { app -> AppIcon(app) { launch(app, d.user) } }
                }
            }

            // 4. The two most used tools, large, with live details.
            fullWidth {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    BigTool(
                        Icons.Rounded.Lock,
                        stringResource(R.string.section_vault),
                        vaultInfo?.let { stringResource(R.string.home_vault_info, it.first, it.second) } ?: "",
                        ToolColors.Vault,
                        onOpenVault,
                        Modifier.weight(1f),
                    )
                    BigTool(
                        Icons.Rounded.Computer,
                        stringResource(R.string.dock_linux),
                        if (engineStatus.linuxInstalled) {
                            stringResource(R.string.home_linux_info, com.spiros.app.remote.LinuxApps.installed(context, storeInstalled).size)
                        } else {
                            stringResource(R.string.home_linux_setup)
                        },
                        ToolColors.Linux,
                        onOpenLinux,
                        Modifier.weight(1f),
                    )
                }
            }
            // 5. The rest, compact, each in its own colour.
            fullWidth {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    smallTools.forEach { t ->
                        SmallTool(t.icon, stringResource(t.label), t.color, t.onClick, Modifier.weight(1f))
                    }
                }
            }

            // Linux programs, opened directly (MetaTrader 5 full screen, terminal, ...).
            if (engineStatus.linuxInstalled) {
                fullWidth { SectionTitle(stringResource(R.string.lapp_title)) }
                items(com.spiros.app.remote.LinuxApps.installed(context, storeInstalled), key = { "lapp-" + it.id }) { app ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                // Downloading or waiting: show its progress in the store.
                                if (com.spiros.app.ui.linux.appTask(engineStatus, app) != null || com.spiros.app.ui.linux.appQueued(engineStatus, app)) {
                                    onOpenStore()
                                } else {
                                    com.spiros.app.remote.LinuxApps.request(app.id)
                                    onOpenLinux()
                                }
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        com.spiros.app.ui.linux.LinuxAppIcon(app, 56.dp, update = app.id in addonUpdates)
                        Text(
                            com.spiros.app.ui.linux.linuxAppLabel(app),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                item(key = "lapp-store") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenStore).padding(vertical = 4.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(66.dp)) {
                            androidx.compose.foundation.Image(
                                androidx.compose.ui.res.painterResource(R.drawable.ic_sc_store),
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                            )
                            // Updates waiting, or downloads running.
                            val badge = addonUpdates.size + engineStatus.queue.size +
                                (if (engineStatus.task?.let { it.active && (it.kind == "apt" || it.kind == "addon") } == true) 1 else 0)
                            if (badge > 0) {
                                Text(
                                    "$badge",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(MaterialTheme.colorScheme.error)
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            stringResource(R.string.store_short),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

        }
    }
}

private fun LazyGridScope.fullWidth(content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }) { content() }


@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
        modifier = modifier.padding(top = 8.dp),
    )
}

@Composable
private fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .padding(top = 8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
    ) {
        Icon(icon, contentDescription = description)
    }
}



@Composable
private fun AppIcon(app: SpaceManager.App, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .alpha(if (app.frozen) 0.4f else 1f)
            .padding(vertical = 4.dp),
    ) {
        val image = remember(app.icon) { app.icon.asImageBitmap() }
        Box {
            Image(image, contentDescription = null, modifier = Modifier.size(54.dp))
            // A small lock tells the space's copy apart from the same app on the phone.
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(ToolColors.Space),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Lock, null, tint = Color.Black, modifier = Modifier.size(9.dp)) }
        }
        Text(
            app.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}

@Composable
private fun NoSpaceCard(onOpenSpace: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(ToolColors.Space.copy(alpha = 0.12f))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Apps, contentDescription = null, tint = ToolColors.Space, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.home_no_space), textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onOpenSpace) { Text(stringResource(R.string.space_create)) }
    }
}
