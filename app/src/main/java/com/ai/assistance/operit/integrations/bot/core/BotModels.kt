package com.ai.assistance.operit.integrations.bot.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 消息接入支持的平台协议 */
enum class BotPlatform {
    ONEBOT11
}

/** 会话类型 */
enum class BotSessionType {
    PRIVATE,
    GROUP
}

/** 通道连接状态 */
enum class BotConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class BotLogLevel {
    INFO,
    WARN,
    ERROR
}

/**
 * 触发策略。默认值取最保守的一组：私聊回，群聊必须 @，不主动插话。
 */
@Serializable
data class BotTriggerPolicy(
    @SerialName("reply_private") val replyPrivate: Boolean = true,
    @SerialName("group_require_at") val groupRequireAt: Boolean = true,
    @SerialName("group_prefixes") val groupPrefixes: List<String> = emptyList(),
    @SerialName("group_keywords") val groupKeywords: List<String> = emptyList(),
    @SerialName("group_random_rate") val groupRandomRate: Int = 0,
    @SerialName("cooldown_seconds") val cooldownSeconds: Int = 0,
    @SerialName("ignore_self") val ignoreSelf: Boolean = true,
    @SerialName("muted_groups") val mutedGroups: List<String> = emptyList(),
    @SerialName("allowed_groups") val allowedGroups: List<String> = emptyList(),
    @SerialName("mention_sender_in_group") val mentionSenderInGroup: Boolean = false
) {
    fun normalized(): BotTriggerPolicy =
        copy(
            groupRandomRate = groupRandomRate.coerceIn(0, 100),
            cooldownSeconds = cooldownSeconds.coerceIn(0, 86_400),
            groupPrefixes = groupPrefixes.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct(),
            groupKeywords = groupKeywords.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct(),
            mutedGroups = mutedGroups.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct(),
            allowedGroups = allowedGroups.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct()
        )
}

/** 一条通道的持久化配置 */
@Serializable
data class BotChannelConfig(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("platform") val platform: BotPlatform = BotPlatform.ONEBOT11,
    @SerialName("enabled") val enabled: Boolean = true,
    /** OneBot v11 正向 WebSocket 地址，例如 ws://192.168.1.10:3001 */
    @SerialName("ws_url") val wsUrl: String = "",
    @SerialName("access_token") val accessToken: String = "",
    /** 可选，空则由 get_login_info 自动获取 */
    @SerialName("self_id") val selfId: String = "",
    @SerialName("reconnect") val reconnect: Boolean = true,
    @SerialName("policy") val policy: BotTriggerPolicy = BotTriggerPolicy(),
    @SerialName("created_at") val createdAt: Long = 0L
) {
    fun displayName(): String = name.trim().takeIf(String::isNotBlank) ?: id.take(8)
}

/** 运行期状态，不持久化 */
data class BotChannelRuntime(
    val channelId: String,
    val status: BotConnectionStatus = BotConnectionStatus.DISCONNECTED,
    val lastError: String? = null,
    val selfId: String? = null,
    val nickname: String? = null,
    val connectedAt: Long? = null,
    val lastMessageAt: Long? = null,
    val receivedCount: Long = 0L,
    val repliedCount: Long = 0L
)

/** 统一入站事件 */
data class BotMessageEvent(
    val channelId: String,
    val platform: BotPlatform,
    val sessionType: BotSessionType,
    val sessionKey: String,
    val messageId: String,
    val senderId: String,
    val senderName: String,
    val groupId: String? = null,
    val groupName: String? = null,
    val text: String,
    val mentionedSelf: Boolean = false,
    val timestamp: Long = 0L,
    /** 平台侧群名片或昵称，用于拼接上下文前缀 */
    val senderDisplayName: String = senderName
)

/** 统一出站消息 */
data class BotOutboundMessage(
    val text: String,
    val replyMessageId: String? = null,
    val atSenderId: String? = null
)

/** 日志条目 */
data class BotLogEntry(
    val timestamp: Long,
    val channelId: String,
    val level: BotLogLevel = BotLogLevel.INFO,
    val message: String
)

/** 全局状态，供前台服务与 UI 观察 */
data class BotBridgeState(
    val isRunning: Boolean = false,
    val enabledChannels: Int = 0,
    val connectedChannels: Int = 0,
    val lastError: String? = null
)

/** 会话在 Operit 内的映射 */
@Serializable
data class BotSessionBinding(
    @SerialName("session_key") val sessionKey: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("updated_at") val updatedAt: Long = 0L
)
