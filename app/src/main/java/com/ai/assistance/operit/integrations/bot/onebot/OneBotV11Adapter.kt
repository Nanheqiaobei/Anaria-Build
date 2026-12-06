package com.ai.assistance.operit.integrations.bot.onebot

import com.ai.assistance.operit.integrations.bot.core.BotChannelConfig
import com.ai.assistance.operit.integrations.bot.core.BotConnectionStatus
import com.ai.assistance.operit.integrations.bot.core.BotLogLevel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * OneBot v11 正向 WebSocket 客户端。
 * 连的是一台协议实现（NapCat / Lagrange / LLOneBot），自身不碰 QQ 协议。
 */
class OneBotV11Adapter(
    private val channel: BotChannelConfig,
    private val scope: CoroutineScope,
    private val listener: Listener
) {

    interface Listener {
        fun onStateChange(status: BotConnectionStatus, error: String?)
        fun onReady(selfId: String, nickname: String?)
        fun onMessage(message: OneBotV11Protocol.ParsedMessage)
        fun onLog(level: BotLogLevel, message: String)
    }

    private val running = AtomicBoolean(false)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<OneBotV11Protocol.ActionResult>>()
    private val echoCounter = AtomicLong(0L)

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var selfId: String? = channel.selfId.trim().takeIf(String::isNotBlank)

    @Volatile
    private var retryAttempt = 0

    @Volatile
    private var reconnectJob: Job? = null

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        connect()
    }

    fun stop() {
        running.set(false)
        reconnectJob?.cancel()
        reconnectJob = null
        failAllPending("channel stopped")
        val socket = webSocket
        webSocket = null
        runCatching { socket?.close(1000, "client stop") }
        listener.onStateChange(BotConnectionStatus.DISCONNECTED, null)
    }

    fun isConnected(): Boolean = webSocket != null

    fun currentSelfId(): String? = selfId

    private fun endpoint(): String {
        val raw = channel.wsUrl.trim()
        val withScheme = when {
            raw.startsWith("ws://") || raw.startsWith("wss://") -> raw
            raw.startsWith("http://") -> "ws://" + raw.removePrefix("http://")
            raw.startsWith("https://") -> "wss://" + raw.removePrefix("https://")
            else -> "ws://$raw"
        }
        val token = channel.accessToken.trim()
        if (token.isEmpty() || withScheme.contains("access_token=")) return withScheme
        val separator = if (withScheme.contains("?")) "&" else "?"
        return "$withScheme$separator" + "access_token=" + java.net.URLEncoder.encode(token, "UTF-8")
    }

    private fun connect() {
        if (!running.get()) return
        val url = endpoint()
        if (url.isBlank()) {
            listener.onStateChange(BotConnectionStatus.ERROR, "WebSocket 地址为空")
            return
        }

        listener.onStateChange(BotConnectionStatus.CONNECTING, null)
        listener.onLog(BotLogLevel.INFO, "正在连接 $url")

        val requestBuilder = Request.Builder().url(url)
        val token = channel.accessToken.trim()
        if (token.isNotEmpty()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val socket = runCatching {
            client.newWebSocket(requestBuilder.build(), socketListener)
        }.getOrElse { error ->
            listener.onLog(BotLogLevel.ERROR, "建立连接失败：${error.message}")
            listener.onStateChange(BotConnectionStatus.ERROR, error.message ?: "connect failed")
            scheduleReconnect()
            null
        }
        webSocket = socket
    }

    private fun scheduleReconnect() {
        if (!running.get() || !channel.reconnect) return
        if (reconnectJob?.isActive == true) return

        retryAttempt = (retryAttempt + 1).coerceAtMost(6)
        val delayMs = (1_000L shl (retryAttempt - 1)).coerceAtMost(30_000L)
        listener.onLog(BotLogLevel.WARN, "${delayMs / 1000} 秒后重连")
        reconnectJob = scope.launch {
            delay(delayMs)
            if (running.get()) connect()
        }
    }

    private val socketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (!running.get()) {
                runCatching { webSocket.close(1000, "client stop") }
                return
            }
            retryAttempt = 0
            this@OneBotV11Adapter.webSocket = webSocket
            listener.onStateChange(BotConnectionStatus.CONNECTED, null)
            listener.onLog(BotLogLevel.INFO, "连接已建立")
            fetchLoginInfo()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            when (val incoming = OneBotV11Protocol.parseIncoming(text, selfId)) {
                is OneBotV11Protocol.Incoming.Action -> {
                    val result = incoming.result
                    val echo = result.echo
                    if (echo != null) {
                        pending.remove(echo)?.complete(result)
                    }
                }

                is OneBotV11Protocol.Incoming.Message -> {
                    val payload = incoming.payload
                    val sid = payload.selfId
                    if (sid != null && sid != selfId) {
                        selfId = sid
                    }
                    listener.onMessage(payload)
                }

                is OneBotV11Protocol.Incoming.Meta -> {
                    if (incoming.metaType == "lifecycle") {
                        listener.onLog(BotLogLevel.INFO, "协议端生命周期事件")
                    }
                }

                is OneBotV11Protocol.Incoming.Notice,
                OneBotV11Protocol.Incoming.Unknown -> Unit
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (this@OneBotV11Adapter.webSocket === webSocket) {
                this@OneBotV11Adapter.webSocket = null
            }
            failAllPending("connection closed")
            if (running.get()) {
                listener.onStateChange(BotConnectionStatus.DISCONNECTED, reason.takeIf(String::isNotBlank))
                listener.onLog(BotLogLevel.WARN, "连接关闭：$code $reason")
                scheduleReconnect()
            } else {
                listener.onStateChange(BotConnectionStatus.DISCONNECTED, null)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (this@OneBotV11Adapter.webSocket === webSocket) {
                this@OneBotV11Adapter.webSocket = null
            }
            failAllPending(t.message ?: "connection failure")
            val reason = t.message ?: ("HTTP ${response?.code}")
            listener.onStateChange(BotConnectionStatus.ERROR, reason)
            listener.onLog(BotLogLevel.ERROR, "连接异常：$reason")
            if (running.get()) {
                scheduleReconnect()
            }
        }
    }

    private fun fetchLoginInfo() {
        scope.launch {
            val echo = nextEcho()
            val deferred = CompletableDeferred<OneBotV11Protocol.ActionResult>()
            pending[echo] = deferred
            val payload = OneBotV11Protocol.buildSimpleAction(
                OneBotV11Protocol.ACTION_GET_LOGIN_INFO,
                echo
            )
            if (webSocket?.send(payload) != true) {
                pending.remove(echo)
                return@launch
            }
            val result = withTimeoutOrNull(10_000L) { deferred.await() }
            pending.remove(echo)
            if (result?.isOk == true) {
                val id = result.stringField("user_id")
                if (!id.isNullOrBlank()) selfId = id
                val nickname = result.stringField("nickname")
                listener.onReady(selfId.orEmpty(), nickname)
                listener.onLog(BotLogLevel.INFO, "已登录：${nickname ?: "?"}(${selfId ?: "?"})")
            } else {
                listener.onLog(BotLogLevel.WARN, "get_login_info 未返回结果")
            }
        }
    }

    suspend fun sendMessage(
        sessionType: String,
        targetId: String,
        text: String,
        replyMessageId: String? = null,
        atUserId: String? = null
    ): Boolean {
        val socket = webSocket
        if (socket == null) {
            listener.onLog(BotLogLevel.WARN, "发送失败：连接未建立")
            return false
        }

        val echo = nextEcho()
        val deferred = CompletableDeferred<OneBotV11Protocol.ActionResult>()
        pending[echo] = deferred

        val action = if (sessionType == "group") {
            OneBotV11Protocol.ACTION_SEND_GROUP_MSG
        } else {
            OneBotV11Protocol.ACTION_SEND_PRIVATE_MSG
        }

        val payload = OneBotV11Protocol.buildSendAction(
            action = action,
            sessionType = sessionType,
            targetId = targetId,
            text = text,
            echo = echo,
            replyMessageId = replyMessageId,
            atUserId = atUserId
        )

        if (!socket.send(payload)) {
            pending.remove(echo)
            listener.onLog(BotLogLevel.WARN, "发送失败：写入 WebSocket 失败")
            return false
        }

        val result = withTimeoutOrNull(20_000L) { deferred.await() }
        pending.remove(echo)
        val ok = result?.isOk == true
        if (!ok) {
            val detail = result?.let { "status=${it.status} retcode=${it.retcode}" } ?: "超时"
            listener.onLog(BotLogLevel.WARN, "发送未确认：$detail")
        }
        return ok
    }

    private fun nextEcho(): String = "operit_" + echoCounter.incrementAndGet()

    private fun failAllPending(reason: String) {
        val snapshot = pending.keys.toList()
        snapshot.forEach { key ->
            pending.remove(key)?.let { deferred ->
                if (!deferred.isCompleted) {
                    deferred.complete(
                        OneBotV11Protocol.ActionResult(
                            echo = key,
                            status = "failed",
                            retcode = -1,
                            data = null
                        )
                    )
                }
            }
        }
        if (snapshot.isNotEmpty()) {
            listener.onLog(BotLogLevel.WARN, "未完成的调用已失败：$reason")
        }
    }
}
