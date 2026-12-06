package com.ai.assistance.operit.integrations.bot.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.botBridgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bot_bridge_preferences"
)

/**
 * 消息接入的持久化层。只存配置和会话映射，运行期状态全部在内存。
 */
class BotChannelPreferences private constructor(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val channelListSerializer = ListSerializer(BotChannelConfig.serializer())
    private val sessionMapSerializer = MapSerializer(String.serializer(), String.serializer())

    val enabledFlow: Flow<Boolean> =
        context.botBridgeDataStore.data.map { preferences -> preferences[KEY_ENABLED] ?: false }

    val channelsFlow: Flow<List<BotChannelConfig>> =
        context.botBridgeDataStore.data.map { preferences ->
            decodeChannels(preferences[KEY_CHANNELS])
        }

    val sessionBindingsFlow: Flow<Map<String, String>> =
        context.botBridgeDataStore.data.map { preferences ->
            decodeSessions(preferences[KEY_SESSIONS])
        }

    suspend fun isEnabled(): Boolean = enabledFlow.first()

    suspend fun setEnabled(enabled: Boolean) {
        context.botBridgeDataStore.edit { preferences ->
            preferences[KEY_ENABLED] = enabled
        }
    }

    suspend fun getChannels(): List<BotChannelConfig> = channelsFlow.first()

    suspend fun getChannel(channelId: String): BotChannelConfig? =
        getChannels().firstOrNull { it.id == channelId }

    suspend fun upsertChannel(channel: BotChannelConfig) {
        context.botBridgeDataStore.edit { preferences ->
            val current = decodeChannels(preferences[KEY_CHANNELS])
            val normalized = channel.copy(policy = channel.policy.normalized())
            val next = current.toMutableList()
            val index = next.indexOfFirst { it.id == normalized.id }
            if (index >= 0) {
                next[index] = normalized
            } else {
                next.add(normalized)
            }
            preferences[KEY_CHANNELS] = json.encodeToString(channelListSerializer, next)
        }
    }

    suspend fun removeChannel(channelId: String) {
        context.botBridgeDataStore.edit { preferences ->
            val next = decodeChannels(preferences[KEY_CHANNELS]).filterNot { it.id == channelId }
            preferences[KEY_CHANNELS] = json.encodeToString(channelListSerializer, next)
            val sessions = decodeSessions(preferences[KEY_SESSIONS])
            val prefix = "$channelId|"
            val filtered = sessions.filterKeys { !it.startsWith(prefix) }
            preferences[KEY_SESSIONS] = json.encodeToString(sessionMapSerializer, filtered)
        }
    }

    suspend fun setChannelEnabled(channelId: String, enabled: Boolean) {
        val channel = getChannel(channelId) ?: return
        upsertChannel(channel.copy(enabled = enabled))
    }

    suspend fun getChatIdForSession(sessionKey: String): String? =
        decodeSessions(context.botBridgeDataStore.data.first()[KEY_SESSIONS])[sessionKey]

    suspend fun bindSession(sessionKey: String, chatId: String) {
        context.botBridgeDataStore.edit { preferences ->
            val sessions = decodeSessions(preferences[KEY_SESSIONS]).toMutableMap()
            sessions[sessionKey] = chatId
            preferences[KEY_SESSIONS] = json.encodeToString(sessionMapSerializer, sessions)
        }
    }

    suspend fun unbindSession(sessionKey: String) {
        context.botBridgeDataStore.edit { preferences ->
            val sessions = decodeSessions(preferences[KEY_SESSIONS]).toMutableMap()
            sessions.remove(sessionKey)
            preferences[KEY_SESSIONS] = json.encodeToString(sessionMapSerializer, sessions)
        }
    }

    suspend fun clearSessions() {
        context.botBridgeDataStore.edit { preferences ->
            preferences.remove(KEY_SESSIONS)
        }
    }

    private fun decodeChannels(raw: String?): List<BotChannelConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(channelListSerializer, raw)
        }.getOrDefault(emptyList())
    }

    private fun decodeSessions(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString(sessionMapSerializer, raw)
        }.getOrDefault(emptyMap())
    }

    companion object {
        private val KEY_ENABLED = booleanPreferencesKey("bot_bridge_enabled")
        private val KEY_CHANNELS = stringPreferencesKey("bot_bridge_channels")
        private val KEY_SESSIONS = stringPreferencesKey("bot_bridge_sessions")

        @Volatile
        private var INSTANCE: BotChannelPreferences? = null

        fun getInstance(context: Context): BotChannelPreferences {
            return INSTANCE ?: synchronized(this) {
                val instance = BotChannelPreferences(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }
    }
}
