package com.ai.assistance.operit.integrations.bot.core

import android.content.Context
import com.ai.assistance.operit.integrations.bot.onebot.OneBotV11Adapter
import com.ai.assistance.operit.integrations.bot.onebot.OneBotV11Protocol
import com.ai.assistance.operit.util.AppLogger
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 消息接入的运行时。进程内单例，真正持有 WebSocket 连接。
 * 前台服务只负责保活，连接管理都在这里。
 */
object BotRuntime {

    private const val TAG = "BotRuntime"
    private const val MAX_LOG_ENTRIES = 300

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var bridge: BotChatBridge? = null

    private val adapters = ConcurrentHashMap<String, OneBotV11Adapter>()
    private val adapterConfigs = ConcurrentHashMap<String, BotChannelConfig>()
    private val sessionLocks = ConcurrentHashMap<String, Mutex>()
    private val lastReplyAt = ConcurrentHashMap<String, Long>()

    private val _state = MutableStateFlow(BotBridgeState())
    val state: StateFlow<BotBridgeState> = _state.asStateFlow()

    private val _channelStates = MutableStateFlow<Map<String, BotChannelRuntime>>(emptyMap())
    val channelStates: StateFlow<Map<String, BotChannelRuntime>> = _channelStates.asStateFlow()

    private val _logs = MutableStateFlow<List<BotLogEntry>>(emptyList())
    val logs: StateFlow<List<BotLogEntry>> = _logs.asStateFlow()

    fun ensureStarted(context: Context, reason: String) {
        val appContextValue = context.applicationContext
        appContext = appContextValue
        if (bridge == null) bridge = BotChatBridge(appContextValue)

        scope.launch {
            try {
                val preferences = BotChannelPreferences.getInstance(appContextValue)
                if (!preferences.isEnabled()) {
                    log("-", BotLogLevel.INFO, "消息接入未开启，跳过：$reason")
                    stopInternal("disabled")
                    return@launch
                }

                val channels = preferences.getChannels()
                    .filter { it.enabled && it.wsUrl.isNotBlank() }

                val configuredIds = channels.map { it.id }.toSet()
                adapters.keys.filter { it !in configuredIds }.forEach { channelId ->
                    stopAdapter(channelId, "配置已移除或停用")
                }

                channels.forEach { channel ->
                    val existing = adapters[channel.id]
                    val previousConfig = adapterConfigs[channel.id]
                    if (existing == null || previousConfig != channel) {
                        stopAdapter(channel.id, "配置变更")
                        startAdapter(channel)
                    }
                }

                _state.value = BotBridgeState(
                    isRunning = true,
                    enabledChannels = channels.size,
                    connectedChannels = _channelStates.value.values.count {
                        it.status == BotConnectionStatus.CONNECTED
                    },
                    lastError = null
                )
                started.set(true)
                AppLogger.i(TAG, "Bot runtime ensured: ${channels.size} channel(s), reason=$reason")
            } catch (error: Exception) {
                AppLogger.e(TAG, "Failed to ensure bot runtime", error)
                _state.value = _state.value.copy(lastError = error.message)
            }
        }
    }

    fun stop(reason: String) {
        scope.launch { stopInternal(reason) }
    }

    fun refreshChannel(channelId: String) {
        val context = appContext ?: return
        ensureStarted(context, "channel refreshed: $channelId")
    }

    fun removeChannel(channelId: String) {
        stopAdapter(channelId, "通道已删除")
        _channelStates.value = _channelStates.value - channelId
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    suspend fun sendTestMessage(
        channelId: String,
        sessionType: BotSessionType,
        targetId: String,
        text: String
    ): Boolean {
        val adapter = adapters[channelId] ?: return false
        val sessionTypeValue = if (sessionType == BotSessionType.GROUP) "group" else "private"
        return adapter.sendMessage(
            sessionType = sessionTypeValue,
            targetId = targetId.trim(),
            text = text
        )
    }

    private suspend fun stopInternal(reason: String) {
        val ids = adapters.keys.toList()
        ids.forEach { channelId -> stopAdapter(channelId, reason) }
        started.set(false)
        _state.value = BotBridgeState(isRunning = false)
        AppLogger.i(TAG, "Bot runtime stopped: $reason")
    }

    private fun startAdapter(channel: BotChannelConfig) {
        updateChannelState(channel.id) {
            it.copy(status = BotConnectionStatus.CONNECTING, lastError = null)
        }

        val adapter = OneBotV11Adapter(
            channel = channel,
            scope = scope,
            listener = object : OneBotV11Adapter.Listener {
                override fun onStateChange(status: BotConnectionStatus, error: String?) {
                    updateChannelState(channel.id) { runtime ->
                        runtime.copy(
                            status = status,
                            lastError = error,
                            connectedAt = if (status == BotConnectionStatus.CONNECTED) {
                                System.currentTimeMillis()
                            } else {
                                runtime.connectedAt
                            }
                        )
                    }
                    refreshAggregateState()
                }

                override fun onReady(selfId: String, nickname: String?) {
                    updateChannelState(channel.id) {
                        it.copy(selfId = selfId, nickname = nickname, status = BotConnectionStatus.CONNECTED)
                    }
                    refreshAggregateState()
                }

                override fun onMessage(message: OneBotV11Protocol.ParsedMessage) {
                    handleIncoming(channel, message)
                }

                override fun onLog(level: BotLogLevel, message: String) {
                    log(channel.id, level, message)
                }
            }
        )

        adapters[channel.id] = adapter
        adapterConfigs[channel.id] = channel
        updateChannelState(channel.id) { it.copy(channelId = channel.id) }
        adapter.start()
    }

    private fun stopAdapter(channelId: String, reason: String) {
        val adapter = adapters.remove(channelId) ?: return
        adapterConfigs.remove(channelId)
        runCatching { adapter.stop() }
        updateChannelState(channelId) {
            it.copy(status = BotConnectionStatus.DISCONNECTED, connectedAt = null)
        }
        log(channelId, BotLogLevel.INFO, "通道已停止：$reason")
        refreshAggregateState()
    }

    private fun handleIncoming(channel: BotChannelConfig, payload: OneBotV11Protocol.ParsedMessage) {
        scope.launch {
            try {
                processIncoming(channel, payload)
            } catch (error: Exception) {
                AppLogger.e(TAG, "Failed to process incoming message", error)
                log(channel.id, BotLogLevel.ERROR, "处理消息失败：${error.message}")
            }
        }
    }

    private suspend fun processIncoming(
        channel: BotChannelConfig,
        payload: OneBotV11Protocol.ParsedMessage
    ) {
        val policy = channel.policy.normalized()
        val adapter = adapters[channel.id]
        val selfId = payload.selfId ?: adapter?.currentSelfId()

        if (policy.ignoreSelf && !selfId.isNullOrBlank() && payload.userId == selfId) {
            return
        }

        val isGroup = payload.isGroup
        val targetId = if (isGroup) payload.groupId.orEmpty() else payload.userId
        if (targetId.isBlank()) return

        val sessionType = if (isGroup) BotSessionType.GROUP else BotSessionType.PRIVATE
        val sessionKey = buildSessionKey(channel.id, sessionType, targetId)
        val now = System.currentTimeMillis()

        updateChannelState(channel.id) {
            it.copy(receivedCount = it.receivedCount + 1, lastMessageAt = now)
        }

        val decision = BotTrigger.decide(
            policy = policy,
            sessionType = sessionType,
            groupId = payload.groupId,
            text = payload.text,
            mentionedSelf = payload.atCount > 0
        )

        if (!decision.respond) {
            log(
                channel.id,
                BotLogLevel.INFO,
                "未触发（${decision.reason}）：${payload.senderName.ifBlank { payload.userId }}"
            )
            return
        }

        if (policy.cooldownSeconds > 0) {
            val last = lastReplyAt[sessionKey] ?: 0L
            if (now - last < policy.cooldownSeconds * 1_000L) {
                log(channel.id, BotLogLevel.INFO, "冷却中，跳过：${payload.senderName}")
                return
            }
        }

        var content = decision.normalizedText
        if (content.isBlank()) {
            content = "在"
        }

        val prompt = buildPrompt(payload, content, isGroup)

        log(
            channel.id,
            BotLogLevel.INFO,
            "收到${if (isGroup) "群" else "私聊"}消息（${decision.reason}）：${payload.senderName.ifBlank { payload.userId }}"
        )

        val lock = lockFor(sessionKey)
        val reply = lock.withLock {
            runCatching { bridge?.ask(sessionKey, prompt) }
                .getOrElse { error ->
                    log(channel.id, BotLogLevel.ERROR, "AI 回复失败：${error.message}")
                    null
                }
        }

        if (reply.isNullOrBlank()) {
            return
        }

        lastReplyAt[sessionKey] = System.currentTimeMillis()

        val pieces = BotReplyFormatter.split(reply)
        if (pieces.isEmpty()) return

        val shouldAtSender = isGroup && policy.mentionSenderInGroup && decision.reason == "mention"
        var sent = 0
        pieces.forEachIndexed { index, piece ->
            val ok = adapter?.sendMessage(
                sessionType = if (isGroup) "group" else "private",
                targetId = targetId,
                text = piece,
                replyMessageId = if (index == 0) payload.messageId.takeIf(String::isNotBlank) else null,
                atUserId = if (index == 0 && shouldAtSender) payload.userId else null
            ) ?: false
            if (ok) sent++
            if (index < pieces.size - 1) delay(400L)
        }

        if (sent > 0) {
            updateChannelState(channel.id) {
                it.copy(repliedCount = it.repliedCount + 1)
            }
            log(channel.id, BotLogLevel.INFO, "已回复 ${pieces.size} 段")
        }
    }

    private fun buildPrompt(
        payload: OneBotV11Protocol.ParsedMessage,
        content: String,
        isGroup: Boolean
    ): String {
        val displayName = payload.card?.takeIf(String::isNotBlank)
            ?: payload.nickname.takeIf(String::isNotBlank)
            ?: payload.userId
        return if (isGroup) {
            "【QQ群聊 ${payload.groupId.orEmpty()}｜$displayName(${payload.userId})】\n$content"
        } else {
            "【QQ私聊｜$displayName(${payload.userId})】\n$content"
        }
    }

    private fun buildSessionKey(
        channelId: String,
        sessionType: BotSessionType,
        targetId: String
    ): String {
        val type = if (sessionType == BotSessionType.GROUP) "group" else "private"
        return "$channelId|$type|$targetId"
    }

    private fun lockFor(key: String): Mutex {
        sessionLocks[key]?.let { return it }
        val created = Mutex()
        return sessionLocks.putIfAbsent(key, created) ?: created
    }

    private fun updateChannelState(
        channelId: String,
        transform: (BotChannelRuntime) -> BotChannelRuntime
    ) {
        val current = _channelStates.value
        val existing = current[channelId] ?: BotChannelRuntime(channelId = channelId)
        _channelStates.value = current + (channelId to transform(existing))
    }

    private fun refreshAggregateState() {
        val runtimes = _channelStates.value
        _state.value = _state.value.copy(
            connectedChannels = runtimes.values.count { it.status == BotConnectionStatus.CONNECTED },
            enabledChannels = adapterConfigs.size
        )
    }

    private fun log(channelId: String, level: BotLogLevel, message: String) {
        val entry = BotLogEntry(
            timestamp = System.currentTimeMillis(),
            channelId = channelId,
            level = level,
            message = message
        )
        val current = _logs.value
        val next = (current + entry).takeLast(MAX_LOG_ENTRIES)
        _logs.value = next

        when (level) {
            BotLogLevel.ERROR -> AppLogger.e(TAG, "[$channelId] $message")
            BotLogLevel.WARN -> AppLogger.w(TAG, "[$channelId] $message")
            BotLogLevel.INFO -> AppLogger.d(TAG, "[$channelId] $message")
        }
    }
}
