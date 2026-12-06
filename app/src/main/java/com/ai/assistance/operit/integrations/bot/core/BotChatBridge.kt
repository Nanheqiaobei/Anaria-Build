package com.ai.assistance.operit.integrations.bot.core

import android.content.Context
import com.ai.assistance.operit.integrations.externalchat.ExternalChatRequest
import com.ai.assistance.operit.integrations.externalchat.ExternalChatRequestExecutor
import com.ai.assistance.operit.util.AppLogger
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 把一条 QQ 消息送进 Operit 现有的 AI 管道，拿回文本。
 * 走的是外部聊天同一条路，不另起一套模型调用。
 */
class BotChatBridge(context: Context) {

    private val appContext = context.applicationContext
    private val executor = ExternalChatRequestExecutor(appContext)
    private val preferences = BotChannelPreferences.getInstance(appContext)

    suspend fun ask(sessionKey: String, text: String, timeoutMs: Long = 240_000L): String {
        val existing = preferences.getChatIdForSession(sessionKey)
        if (existing.isNullOrBlank()) {
            // 首次收到某个会话的消息时要新建 Operit 会话，而新建会切换当前会话。
            // 两个群同时到达首条消息时，必须串行建会话，否则消息会落到别人的会话里。
            return creationLock.withLock { askLocked(sessionKey, text, timeoutMs) }
        }
        return askLocked(sessionKey, text, timeoutMs)
    }

    private suspend fun askLocked(sessionKey: String, text: String, timeoutMs: Long): String {
        val boundChatId = preferences.getChatIdForSession(sessionKey)
        val request = ExternalChatRequest(
            requestId = UUID.randomUUID().toString(),
            message = text,
            group = CHAT_GROUP,
            createNewChat = boundChatId.isNullOrBlank(),
            chatId = boundChatId,
            createIfNone = true,
            showFloating = false,
            returnToolStatus = false,
            timeoutMs = timeoutMs
        )

        val result = executor.execute(request)
        if (!result.success) {
            val message = result.error?.takeIf(String::isNotBlank) ?: "AI 未返回结果"
            AppLogger.w(TAG, "ask failed: $message")
            throw IllegalStateException(message)
        }

        val chatId = result.chatId
        if (!chatId.isNullOrBlank() && chatId != boundChatId) {
            preferences.bindSession(sessionKey, chatId)
        }

        val reply = BotReplyFormatter.sanitize(result.aiResponse)
        if (reply.isEmpty()) {
            throw IllegalStateException("AI 返回空文本")
        }
        return reply
    }

    companion object {
        private const val TAG = "BotChatBridge"
        const val CHAT_GROUP = "消息接入"
        private val creationLock = Mutex()
    }
}
