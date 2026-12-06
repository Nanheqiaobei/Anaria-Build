package com.ai.assistance.operit.integrations.bot.core

import android.content.Context
import com.ai.assistance.operit.api.chat.AIForegroundService
import com.ai.assistance.operit.util.AppLogger
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * App 回到前台时，如果消息接入是开启的，就把前台服务拉起来。
 * 和外部 HTTP 服务的自动恢复保持同一套行为。
 */
object BotBridgeAutoStarter {

    private const val TAG = "BotBridgeAutoStart"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ensureInProgress = AtomicBoolean(false)

    fun ensureRunningIfEnabled(context: Context, reason: String) {
        val appContext = context.applicationContext
        if (!ensureInProgress.compareAndSet(false, true)) {
            AppLogger.d(TAG, "Skip ensure because a previous check is still running: $reason")
            return
        }

        scope.launch {
            try {
                val preferences = BotChannelPreferences.getInstance(appContext)
                if (!preferences.isEnabled()) {
                    AppLogger.d(TAG, "Bot bridge disabled, skip auto start: $reason")
                    return@launch
                }
                AppLogger.i(TAG, "Auto starting bot bridge: $reason")
                AIForegroundService.ensureRunningForBotBridge(appContext)
            } catch (error: Exception) {
                AppLogger.e(TAG, "Failed to auto start bot bridge: $reason", error)
            } finally {
                ensureInProgress.set(false)
            }
        }
    }
}
