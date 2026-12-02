package com.ai.assistance.operit.data.model

/** 会话列表用的最后一条消息摘要，避免为每条会话加载完整消息列表 */
data class ChatLastMessage(
        val chatId: String,
        val sender: String,
        val content: String,
        val timestamp: Long,
)
