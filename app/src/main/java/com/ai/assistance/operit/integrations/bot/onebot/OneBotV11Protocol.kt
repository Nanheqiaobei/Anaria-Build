package com.ai.assistance.operit.integrations.bot.onebot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * OneBot v11 报文处理。只用 JsonElement 手工拆包，不依赖严格的 schema，
 * 因为不同实现（NapCat / Lagrange / LLOneBot）在可选字段上并不一致。
 */
object OneBotV11Protocol {

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    const val ACTION_SEND_PRIVATE_MSG = "send_private_msg"
    const val ACTION_SEND_GROUP_MSG = "send_group_msg"
    const val ACTION_GET_LOGIN_INFO = "get_login_info"
    const val ACTION_GET_GROUP_INFO = "get_group_info"

    /** 一条消息事件的解包结果 */
    data class ParsedMessage(
        val messageType: String,
        val subType: String?,
        val messageId: String,
        val userId: String,
        val nickname: String,
        val card: String?,
        val groupId: String?,
        val text: String,
        val atCount: Int,
        val replyId: String?,
        val timestamp: Long,
        val selfId: String?
    ) {
        val isGroup: Boolean get() = messageType == "group"

        /** 群名片优先，其次昵称，最后用 QQ 号 */
        val senderName: String
            get() =
                card?.takeIf(String::isNotBlank)
                    ?: nickname.takeIf(String::isNotBlank)
                    ?: userId
    }

    /** 动作回包 */
    data class ActionResult(
        val echo: String?,
        val status: String?,
        val retcode: Int?,
        val data: JsonObject?
    ) {
        val isOk: Boolean get() = status == "ok" && (retcode == null || retcode == 0)

        fun messageId(): String? = data?.get("message_id")?.stringOrNull()

        fun stringField(name: String): String? = data?.get(name)?.stringOrNull()
    }

    sealed interface Incoming {
        data class Message(val payload: ParsedMessage) : Incoming
        data class Meta(val metaType: String, val selfId: String?) : Incoming
        data class Notice(val noticeType: String, val selfId: String?) : Incoming
        data class Action(val result: ActionResult) : Incoming
        data object Unknown : Incoming
    }

    fun parseIncoming(raw: String, fallbackSelfId: String? = null): Incoming {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
            ?: return Incoming.Unknown

        val echo = root["echo"]?.stringOrNull()
        val status = root["status"]?.stringOrNull()
        val retcode = root["retcode"]?.intOrNull()
        if (echo != null || status != null || retcode != null) {
            return Incoming.Action(
                ActionResult(
                    echo = echo,
                    status = status,
                    retcode = retcode,
                    data = root["data"] as? JsonObject
                )
            )
        }

        val postType = root["post_type"]?.stringOrNull() ?: return Incoming.Unknown
        val selfId = root["self_id"]?.stringOrNull() ?: fallbackSelfId

        return when (postType) {
            "message", "message_sent" -> Incoming.Message(parseMessage(root, selfId))
            "meta_event" -> Incoming.Meta(
                metaType = root["meta_event_type"]?.stringOrNull().orEmpty(),
                selfId = selfId
            )
            "notice" -> Incoming.Notice(
                noticeType = root["notice_type"]?.stringOrNull().orEmpty(),
                selfId = selfId
            )
            else -> Incoming.Unknown
        }
    }

    private fun parseMessage(root: JsonObject, selfId: String?): ParsedMessage {
        val messageType = root["message_type"]?.stringOrNull().orEmpty()
        val sender = root["sender"] as? JsonObject
        val nickname = sender?.get("nickname")?.stringOrNull().orEmpty()
        val card = sender?.get("card")?.stringOrNull()

        val extracted = extractText(root["message"], selfId)

        return ParsedMessage(
            messageType = messageType,
            subType = root["sub_type"]?.stringOrNull(),
            messageId = root["message_id"]?.stringOrNull().orEmpty(),
            userId = root["user_id"]?.stringOrNull().orEmpty(),
            nickname = nickname,
            card = card?.takeIf(String::isNotBlank),
            groupId = root["group_id"]?.stringOrNull(),
            text = extracted.first.trim(),
            atCount = extracted.second,
            replyId = extracted.third,
            timestamp = root["time"]?.longOrNull() ?: (System.currentTimeMillis() / 1000L),
            selfId = selfId
        )
    }

    /**
     * 把消息段数组（或 CQ 码字符串）转成可读文本。
     * 返回值依次是：文本、@自己的次数、引用消息 id。
     */
    fun extractText(
        messageElement: JsonElement?,
        selfId: String?
    ): Triple<String, Int, String?> {
        if (messageElement == null || messageElement is JsonNull) return Triple("", 0, null)

        return when (messageElement) {
            is JsonArray -> extractFromSegments(messageElement, selfId)
            is JsonPrimitive -> extractFromCqString(messageElement.contentOrNull.orEmpty(), selfId)
            else -> Triple("", 0, null)
        }
    }

    private fun extractFromSegments(
        segments: JsonArray,
        selfId: String?
    ): Triple<String, Int, String?> {
        val builder = StringBuilder()
        var atCount = 0
        var replyId: String? = null

        for (segment in segments) {
            val obj = segment as? JsonObject ?: continue
            val type = obj["type"]?.stringOrNull().orEmpty()
            val data = obj["data"] as? JsonObject
            when (type) {
                "text" -> builder.append(data?.get("text")?.stringOrNull().orEmpty())
                "at" -> {
                    val qq = data?.get("qq")?.stringOrNull()
                    if (qq != null && selfId != null && qq == selfId) {
                        atCount++
                    } else if (qq == "all") {
                        builder.append("@全体成员")
                    } else if (!qq.isNullOrBlank()) {
                        builder.append("@$qq")
                    }
                }
                "reply" -> replyId = data?.get("id")?.stringOrNull()
                "image" -> builder.append("[图片]")
                "face" -> builder.append("[表情]")
                "record" -> builder.append("[语音]")
                "video" -> builder.append("[视频]")
                "file" -> builder.append("[文件]")
                "forward" -> builder.append("[合并转发]")
                "json", "xml", "markdown" -> builder.append("[卡片消息]")
                else -> Unit
            }
        }

        return Triple(builder.toString(), atCount, replyId)
    }

    private val CQ_PATTERN = Regex("\\[CQ:([a-zA-Z_]+)((?:,[^\\]]*)?)\\]")

    private fun extractFromCqString(
        raw: String,
        selfId: String?
    ): Triple<String, Int, String?> {
        val builder = StringBuilder()
        var atCount = 0
        var replyId: String? = null
        var cursor = 0

        for (match in CQ_PATTERN.findAll(raw)) {
            if (match.range.first > cursor) {
                builder.append(raw.substring(cursor, match.range.first))
            }
            val type = match.groupValues[1]
            val params = parseCqParams(match.groupValues[2])
            when (type) {
                "at" -> {
                    val qq = params["qq"]
                    if (qq != null && selfId != null && qq == selfId) atCount++
                    else if (qq == "all") builder.append("@全体成员")
                    else if (!qq.isNullOrBlank()) builder.append("@$qq")
                }
                "reply" -> replyId = params["id"]
                "image" -> builder.append("[图片]")
                "face" -> builder.append("[表情]")
                "record" -> builder.append("[语音]")
                "video" -> builder.append("[视频]")
                "file" -> builder.append("[文件]")
                else -> Unit
            }
            cursor = match.range.last + 1
        }

        if (cursor < raw.length) {
            builder.append(raw.substring(cursor))
        }

        return Triple(builder.toString(), atCount, replyId)
    }

    private fun parseCqParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.trimStart(',')
            .split(',')
            .mapNotNull { part ->
                val index = part.indexOf('=')
                if (index <= 0) null else part.substring(0, index) to unescapeCq(part.substring(index + 1))
            }
            .toMap()
    }

    private fun unescapeCq(value: String): String =
        value
            .replace("&#44;", ",")
            .replace("&#91;", "[")
            .replace("&#93;", "]")
            .replace("&amp;", "&")

    /** 构造发送动作，echo 用于关联回包 */
    fun buildSendAction(
        action: String,
        sessionType: String,
        targetId: String,
        text: String,
        echo: String,
        replyMessageId: String? = null,
        atUserId: String? = null
    ): String {
        val message = buildJsonArray {
            if (!replyMessageId.isNullOrBlank()) {
                add(
                    buildJsonObject {
                        put("type", "reply")
                        put("data", buildJsonObject { put("id", replyMessageId) })
                    }
                )
            }
            if (!atUserId.isNullOrBlank()) {
                add(
                    buildJsonObject {
                        put("type", "at")
                        put("data", buildJsonObject { put("qq", atUserId) })
                    }
                )
            }
            add(
                buildJsonObject {
                    put("type", "text")
                    put("data", buildJsonObject { put("text", text) })
                }
            )
        }

        val params = buildJsonObject {
            val numericTarget = targetId.toLongOrNull()
            if (sessionType == "group") {
                if (numericTarget != null) put("group_id", numericTarget) else put("group_id", targetId)
            } else {
                if (numericTarget != null) put("user_id", numericTarget) else put("user_id", targetId)
            }
            put("message", message)
            put("auto_escape", false)
            put("echo", echo)
        }

        return buildJsonObject {
            put("action", action)
            put("params", params)
        }.toString()
    }

    fun buildSimpleAction(action: String, echo: String): String =
        buildJsonObject {
            put("action", action)
            put("params", buildJsonObject { })
            put("echo", echo)
        }.toString()

    fun JsonElement.stringOrNull(): String? =
        (this as? JsonPrimitive)?.contentOrNull

    fun JsonElement.intOrNull(): Int? = stringOrNull()?.toIntOrNull()

    fun JsonElement.longOrNull(): Long? = stringOrNull()?.toLongOrNull()
}
