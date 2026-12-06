package com.ai.assistance.operit.ui.features.botbridge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ai.assistance.operit.R
import com.ai.assistance.operit.integrations.bot.core.BotChannelConfig
import com.ai.assistance.operit.integrations.bot.core.BotLogLevel
import com.ai.assistance.operit.integrations.bot.core.BotRuntime
import com.ai.assistance.operit.integrations.bot.core.BotSessionType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val TIME_FORMAT = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

@Composable
fun BotChannelEditorDialog(
    channel: BotChannelConfig,
    onDismiss: () -> Unit,
    onSave: (BotChannelConfig) -> Unit
) {
    var name by remember { mutableStateOf(channel.name) }
    var wsUrl by remember { mutableStateOf(channel.wsUrl) }
    var accessToken by remember { mutableStateOf(channel.accessToken) }
    var selfId by remember { mutableStateOf(channel.selfId) }
    var enabled by remember { mutableStateOf(channel.enabled) }

    var replyPrivate by remember { mutableStateOf(channel.policy.replyPrivate) }
    var requireAt by remember { mutableStateOf(channel.policy.groupRequireAt) }
    var prefixesText by remember {
        mutableStateOf(channel.policy.groupPrefixes.joinToString(","))
    }
    var keywordsText by remember {
        mutableStateOf(channel.policy.groupKeywords.joinToString(","))
    }
    var randomText by remember { mutableStateOf(channel.policy.groupRandomRate.toString()) }
    var cooldownText by remember { mutableStateOf(channel.policy.cooldownSeconds.toString()) }
    var mentionBack by remember { mutableStateOf(channel.policy.mentionSenderInGroup) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bot_bridge_editor_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.bot_bridge_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wsUrl,
                    onValueChange = { wsUrl = it },
                    label = { Text(stringResource(R.string.bot_bridge_ws_url)) },
                    placeholder = { Text("ws://192.168.1.10:3001") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accessToken,
                    onValueChange = { accessToken = it },
                    label = { Text(stringResource(R.string.bot_bridge_token)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = selfId,
                    onValueChange = { selfId = it },
                    label = { Text(stringResource(R.string.bot_bridge_self_id)) },
                    supportingText = { Text(stringResource(R.string.bot_bridge_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()

                ToggleRow(
                    title = stringResource(R.string.bot_bridge_reply_private),
                    checked = replyPrivate,
                    onCheckedChange = { replyPrivate = it }
                )
                ToggleRow(
                    title = stringResource(R.string.bot_bridge_group_require_at),
                    checked = requireAt,
                    onCheckedChange = { requireAt = it }
                )
                ToggleRow(
                    title = stringResource(R.string.bot_bridge_mention_back),
                    checked = mentionBack,
                    onCheckedChange = { mentionBack = it }
                )

                OutlinedTextField(
                    value = prefixesText,
                    onValueChange = { prefixesText = it },
                    label = { Text(stringResource(R.string.bot_bridge_group_prefixes)) },
                    supportingText = { Text(stringResource(R.string.bot_bridge_comma_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keywordsText,
                    onValueChange = { keywordsText = it },
                    label = { Text(stringResource(R.string.bot_bridge_group_keywords)) },
                    supportingText = { Text(stringResource(R.string.bot_bridge_comma_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = randomText,
                        onValueChange = { randomText = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.bot_bridge_group_random)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cooldownText,
                        onValueChange = { cooldownText = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.bot_bridge_cooldown)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                ToggleRow(
                    title = stringResource(R.string.bot_bridge_channel_enabled),
                    checked = enabled,
                    onCheckedChange = { enabled = it }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val policy = channel.policy.copy(
                        replyPrivate = replyPrivate,
                        groupRequireAt = requireAt,
                        groupPrefixes = splitCsv(prefixesText),
                        groupKeywords = splitCsv(keywordsText),
                        groupRandomRate = randomText.toIntOrNull() ?: 0,
                        cooldownSeconds = cooldownText.toIntOrNull() ?: 0,
                        mentionSenderInGroup = mentionBack
                    ).normalized()

                    onSave(
                        channel.copy(
                            name = name.trim(),
                            wsUrl = wsUrl.trim(),
                            accessToken = accessToken.trim(),
                            selfId = selfId.trim(),
                            enabled = enabled,
                            policy = policy
                        )
                    )
                }
            ) {
                Text(stringResource(R.string.bot_bridge_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.bot_bridge_cancel))
            }
        }
    )
}

@Composable
fun BotTestSendDialog(
    channel: BotChannelConfig,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var sessionType by remember { mutableStateOf(BotSessionType.PRIVATE) }
    var targetId by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("测试消息") }
    var sending by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bot_bridge_test)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sessionType == BotSessionType.PRIVATE,
                        onClick = { sessionType = BotSessionType.PRIVATE },
                        label = { Text(stringResource(R.string.bot_bridge_private)) }
                    )
                    FilterChip(
                        selected = sessionType == BotSessionType.GROUP,
                        onClick = { sessionType = BotSessionType.GROUP },
                        label = { Text(stringResource(R.string.bot_bridge_group)) }
                    )
                }
                OutlinedTextField(
                    value = targetId,
                    onValueChange = { targetId = it },
                    label = { Text(stringResource(R.string.bot_bridge_target)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.bot_bridge_message)) },
                    modifier = Modifier.fillMaxWidth()
                )
                resultText?.let { result ->
                    Text(result, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !sending && targetId.isNotBlank() && text.isNotBlank(),
                onClick = {
                    sending = true
                    resultText = null
                    scope.launch {
                        val ok = BotRuntime.sendTestMessage(
                            channelId = channel.id,
                            sessionType = sessionType,
                            targetId = targetId,
                            text = text
                        )
                        sending = false
                        resultText = if (ok) {
                            context.getString(R.string.bot_bridge_send_ok)
                        } else {
                            context.getString(R.string.bot_bridge_send_failed)
                        }
                    }
                }
            ) {
                Icon(Icons.Default.Send, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.bot_bridge_send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.bot_bridge_cancel))
            }
        }
    )
}

@Composable
fun BotLogsDialog(onDismiss: () -> Unit) {
    val logs by BotRuntime.logs.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bot_bridge_logs)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (logs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.bot_bridge_logs_empty),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    logs.asReversed().forEach { entry ->
                        val color = when (entry.level) {
                            BotLogLevel.ERROR -> MaterialTheme.colorScheme.error
                            BotLogLevel.WARN -> MaterialTheme.colorScheme.tertiary
                            BotLogLevel.INFO -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = "${TIME_FORMAT.format(Date(entry.timestamp))}  ${entry.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = color,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.bot_bridge_close))
            }
        },
        dismissButton = {
            TextButton(onClick = { BotRuntime.clearLogs() }) {
                Text(stringResource(R.string.bot_bridge_clear_logs))
            }
        }
    )
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun splitCsv(raw: String): List<String> {
    return raw.split(",", "，")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}
