package com.ai.assistance.operit.ui.features.botbridge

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ai.assistance.operit.R
import com.ai.assistance.operit.api.chat.AIForegroundService
import com.ai.assistance.operit.integrations.bot.core.BotBridgeState
import com.ai.assistance.operit.integrations.bot.core.BotChannelConfig
import com.ai.assistance.operit.integrations.bot.core.BotChannelPreferences
import com.ai.assistance.operit.integrations.bot.core.BotChannelRuntime
import com.ai.assistance.operit.integrations.bot.core.BotConnectionStatus
import com.ai.assistance.operit.integrations.bot.core.BotRuntime
import com.ai.assistance.operit.ui.components.CustomScaffold
import java.util.UUID
import kotlinx.coroutines.launch

/**
 * 消息接入主界面：总开关、通道列表、运行状态与日志入口。
 */
@Composable
fun BotBridgeScreen(onBackPressed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { BotChannelPreferences.getInstance(context) }

    val enabled by preferences.enabledFlow.collectAsState(initial = false)
    val channels by preferences.channelsFlow.collectAsState(initial = emptyList())
    val runtimes by BotRuntime.channelStates.collectAsState()
    val bridgeState by BotRuntime.state.collectAsState()

    var editingChannel by remember { mutableStateOf<BotChannelConfig?>(null) }
    var testingChannel by remember { mutableStateOf<BotChannelConfig?>(null) }
    var showLogs by remember { mutableStateOf(false) }
    val defaultChannelName = stringResource(R.string.bot_bridge_default_name)

    CustomScaffold { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackPressed) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null
                    )
                }
                Text(
                    text = stringResource(R.string.nav_bot_bridge),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            EnableCard(
                enabled = enabled,
                state = bridgeState,
                onToggle = { next ->
                    scope.launch {
                        preferences.setEnabled(next)
                        if (next) {
                            AIForegroundService.ensureRunningForBotBridge(context)
                        } else {
                            BotRuntime.stop("disabled by user")
                            AIForegroundService.stopBotBridge(context)
                        }
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.bot_bridge_channels),
                    style = MaterialTheme.typography.titleMedium
                )
                Row {
                    TextButton(onClick = { showLogs = true }) {
                        Text(stringResource(R.string.bot_bridge_logs))
                    }
                    OutlinedButton(
                        onClick = {
                            editingChannel = BotChannelConfig(
                                id = UUID.randomUUID().toString(),
                                name = defaultChannelName,
                                createdAt = System.currentTimeMillis()
                            )
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.bot_bridge_add))
                    }
                }
            }

            if (channels.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = stringResource(R.string.bot_bridge_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                channels.forEach { channel ->
                    ChannelCard(
                        channel = channel,
                        runtime = runtimes[channel.id],
                        onToggleEnabled = { next ->
                            scope.launch {
                                preferences.setChannelEnabled(channel.id, next)
                                if (next && enabled) {
                                    BotRuntime.refreshChannel(channel.id)
                                } else {
                                    BotRuntime.removeChannel(channel.id)
                                }
                            }
                        },
                        onEdit = { editingChannel = channel },
                        onTest = { testingChannel = channel },
                        onDelete = {
                            scope.launch {
                                BotRuntime.removeChannel(channel.id)
                                preferences.removeChannel(channel.id)
                            }
                        }
                    )
                }
            }

            Text(
                text = stringResource(R.string.bot_bridge_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    editingChannel?.let { channel ->
        BotChannelEditorDialog(
            channel = channel,
            onDismiss = { editingChannel = null },
            onSave = { updated ->
                scope.launch {
                    preferences.upsertChannel(updated)
                    editingChannel = null
                    if (enabled && updated.enabled) {
                        BotRuntime.refreshChannel(updated.id)
                        AIForegroundService.ensureRunningForBotBridge(context)
                    }
                }
            }
        )
    }

    testingChannel?.let { channel ->
        BotTestSendDialog(
            channel = channel,
            onDismiss = { testingChannel = null }
        )
    }

    if (showLogs) {
        BotLogsDialog(onDismiss = { showLogs = false })
    }
}

@Composable
private fun EnableCard(
    enabled: Boolean,
    state: BotBridgeState,
    onToggle: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.bot_bridge_enable),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.bot_bridge_enable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = onToggle)
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(
                    R.string.bot_bridge_summary,
                    state.connectedChannels,
                    state.enabledChannels
                ),
                style = MaterialTheme.typography.bodySmall
            )
            state.lastError?.takeIf { it.isNotBlank() }?.let { error ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ChannelCard(
    channel: BotChannelConfig,
    runtime: BotChannelRuntime?,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    val status = runtime?.status ?: BotConnectionStatus.DISCONNECTED

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDot(status = status)
                Spacer(Modifier.size(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.displayName(),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = channel.wsUrl.ifBlank { stringResource(R.string.bot_bridge_no_url) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = channel.enabled, onCheckedChange = onToggleEnabled)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText(status, runtime),
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor(status)
                )
                Row {
                    IconButton(onClick = onTest) {
                        Icon(Icons.Default.Send, contentDescription = stringResource(R.string.bot_bridge_test))
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.bot_bridge_edit))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.bot_bridge_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            runtime?.let {
                Text(
                    text = stringResource(
                        R.string.bot_bridge_counters,
                        it.receivedCount,
                        it.repliedCount
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusDot(status: BotConnectionStatus) {
    Box(
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(statusColor(status))
    )
}

@Composable
private fun statusColor(status: BotConnectionStatus): Color {
    return when (status) {
        BotConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.primary
        BotConnectionStatus.CONNECTING -> MaterialTheme.colorScheme.tertiary
        BotConnectionStatus.ERROR -> MaterialTheme.colorScheme.error
        BotConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.outline
    }
}

@Composable
private fun statusText(status: BotConnectionStatus, runtime: BotChannelRuntime?): String {
    val base = when (status) {
        BotConnectionStatus.CONNECTED -> stringResource(R.string.bot_bridge_status_connected)
        BotConnectionStatus.CONNECTING -> stringResource(R.string.bot_bridge_status_connecting)
        BotConnectionStatus.ERROR -> stringResource(R.string.bot_bridge_status_error)
        BotConnectionStatus.DISCONNECTED -> stringResource(R.string.bot_bridge_status_disconnected)
    }
    val error = runtime?.lastError?.takeIf { it.isNotBlank() }
    return if (error != null && status == BotConnectionStatus.ERROR) "$base：$error" else base
}
