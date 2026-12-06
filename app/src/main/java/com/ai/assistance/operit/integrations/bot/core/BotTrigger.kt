package com.ai.assistance.operit.integrations.bot.core

import kotlin.random.Random

/**
 * 触发判定。纯函数，不碰状态，方便单独验逻辑。
 */
object BotTrigger {

    data class Decision(
        val respond: Boolean,
        val reason: String,
        /** 去掉触发前缀之后真正送给模型的文本 */
        val normalizedText: String
    )

    fun decide(
        policy: BotTriggerPolicy,
        sessionType: BotSessionType,
        groupId: String?,
        text: String,
        mentionedSelf: Boolean,
        random: Random = Random.Default
    ): Decision {
        val normalizedPolicy = policy.normalized()
        val trimmed = text.trim()

        if (sessionType == BotSessionType.PRIVATE) {
            return Decision(
                respond = normalizedPolicy.replyPrivate,
                reason = if (normalizedPolicy.replyPrivate) "private" else "private_disabled",
                normalizedText = trimmed
            )
        }

        val gid = groupId.orEmpty()
        if (normalizedPolicy.allowedGroups.isNotEmpty() && gid !in normalizedPolicy.allowedGroups) {
            return Decision(false, "group_not_allowed", trimmed)
        }
        if (gid.isNotEmpty() && gid in normalizedPolicy.mutedGroups) {
            return Decision(false, "group_muted", trimmed)
        }

        if (normalizedPolicy.groupRequireAt && mentionedSelf) {
            return Decision(true, "mention", trimmed)
        }

        normalizedPolicy.groupPrefixes.firstOrNull { prefix ->
            trimmed.startsWith(prefix)
        }?.let { prefix ->
            return Decision(true, "prefix", trimmed.removePrefix(prefix).trim())
        }

        normalizedPolicy.groupKeywords.firstOrNull { keyword ->
            trimmed.contains(keyword, ignoreCase = true)
        }?.let {
            return Decision(true, "keyword", trimmed)
        }

        if (normalizedPolicy.groupRandomRate > 0) {
            val roll = random.nextInt(100) + 1
            if (roll <= normalizedPolicy.groupRandomRate) {
                return Decision(true, "random", trimmed)
            }
        }

        return Decision(false, "no_match", trimmed)
    }
}
