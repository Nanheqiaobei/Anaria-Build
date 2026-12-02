package com.ai.assistance.operit.ui.features.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ai.assistance.operit.data.model.ChatMessage

/**
 * 上下文占用分项（估算）。各项数值来自会话消息长度换算，systemPrompt 与 tools 为剩余差值的拆分，
 * 因此只用于观察构成比例，不作为计费依据。
 */
data class ContextBreakdown(
    val systemPrompt: Long = 0L,
    val tools: Long = 0L,
    val files: Long = 0L,
    val toolResults: Long = 0L,
    val conversation: Long = 0L,
    val remaining: Long = 0L,
    val used: Long = 0L,
    val limit: Long = 0L,
    val cacheHitRate: Double? = null,
) {
    val total: Long
        get() = used + remaining
}

private fun estimateTokens(text: String): Long {
    if (text.isEmpty()) return 0L
    // 中文约 1.5 字/token，中英混合按 2.5 字/token 估算
    return (text.length / 2.5).toLong().coerceAtLeast(1L)
}

fun estimateContextBreakdown(
    messages: List<ChatMessage>,
    usedTokens: Long,
    limitTokens: Long,
): ContextBreakdown {
    var toolResults = 0L
    var files = 0L
    var conversation = 0L
    for (message in messages) {
        val length = estimateTokens(message.content)
        val content = message.content
        when {
            message.sender == "tool" || content.contains("<tool_result") -> toolResults += length
            content.contains("<attachment") || content.contains("file://") -> files += length
            else -> conversation += length
        }
    }
    val known = toolResults + files + conversation
    val overhead = (usedTokens - known).coerceAtLeast(0L)
    val systemPrompt = (overhead * 0.35).toLong()
    val tools = overhead - systemPrompt
    val lastAi = messages.lastOrNull { it.sender == "ai" }
    val cacheHitRate =
        lastAi?.let { message ->
            if (message.inputTokens > 0L) {
                message.cachedInputTokens.toDouble() / message.inputTokens.toDouble()
            } else {
                null
            }
        }
    return ContextBreakdown(
        systemPrompt = systemPrompt,
        tools = tools,
        files = files,
        toolResults = toolResults,
        conversation = conversation,
        remaining = (limitTokens - usedTokens).coerceAtLeast(0L),
        used = usedTokens,
        limit = limitTokens,
        cacheHitRate = cacheHitRate,
    )
}

private fun formatTokens(value: Long): String {
    return when {
        value >= 1_000_000L -> String.format("%.1fM", value / 1_000_000.0)
        value >= 1_000L -> "${value / 1000}k"
        else -> value.toString()
    }
}

@Composable
fun ContextUsagePanel(breakdown: ContextBreakdown, modifier: Modifier = Modifier) {
    val percent =
        if (breakdown.limit > 0L) {
            (breakdown.used.toDouble() / breakdown.limit.toDouble() * 100.0).coerceIn(0.0, 999.0)
        } else {
            0.0
        }
    val systemColor = Color(0xFF9C8CFF)
    val toolColor = Color(0xFF5FA8FF)
    val toolResultColor = Color(0xFFFFA64D)
    val fileColor = Color(0xFF4CD07D)
    val conversationColor = Color(0xFF6FA8FF)
    val remainingColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "上下文占用",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "分段",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "估算",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = formatTokens(breakdown.used),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = " / ${formatTokens(breakdown.limit)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.weight(1f))
            breakdown.cacheHitRate?.let { rate ->
                Text(
                    text = "缓存命中 ${"%.1f".format(rate * 100)}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF4CD07D),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "已用 ${percent.toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        val totalForBar =
            (breakdown.systemPrompt + breakdown.tools + breakdown.files +
                    breakdown.toolResults + breakdown.conversation + breakdown.remaining)
                .coerceAtLeast(1L)
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(remainingColor)
        ) {
            listOf(
                breakdown.systemPrompt to systemColor,
                breakdown.tools to toolColor,
                breakdown.files to fileColor,
                breakdown.toolResults to toolResultColor,
                breakdown.conversation to conversationColor,
            ).forEach { (value, color) ->
                if (value > 0L) {
                    Box(
                        modifier =
                            Modifier.weight(value.toFloat() / totalForBar.toFloat())
                                .height(8.dp)
                                .background(color)
                    )
                }
            }
            if (breakdown.remaining > 0L) {
                Box(modifier = Modifier.weight(breakdown.remaining.toFloat() / totalForBar.toFloat()))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContextLegendChip("系统提示词", breakdown.systemPrompt, systemColor, Modifier.weight(1f))
            ContextLegendChip("工具", breakdown.tools, toolColor, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContextLegendChip("文件", breakdown.files, fileColor, Modifier.weight(1f))
            ContextLegendChip("工具结果", breakdown.toolResults, toolResultColor, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContextLegendChip("会话内容", breakdown.conversation, conversationColor, Modifier.weight(1f))
            ContextLegendChip("剩余", breakdown.remaining, remainingColor, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ContextLegendChip(label: String, value: Long, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = formatTokens(value),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}