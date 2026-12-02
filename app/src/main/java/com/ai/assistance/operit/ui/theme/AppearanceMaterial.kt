package com.ai.assistance.operit.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ai.assistance.operit.data.preferences.ThemePreferenceSnapshot

enum class AppearanceGlassMode {
    NONE,
    LIQUID,
    WATER,
}

/**
 * 全局外观材质。页面只读取这一层，不再分别判断状态栏、工具栏、抽屉、卡片等开关。
 *
 * 这是预设系统的第一版，后续新增主题只需要在 [AppearanceMaterial.Presets] 里增加预设，
 * 不需要再给页面加新的布尔开关。
 */
data class AppearanceMaterial(
    val id: String,
    val glassMode: AppearanceGlassMode,
    val surfaceAlpha: Float,
    val containerAlpha: Float,
    val inputAlpha: Float,
    val topBarAlpha: Float,
    val dialogAlpha: Float,
    val statusBarAlpha: Float,
    val navigationBarAlpha: Float,
    val blurRadius: Dp,
    val shadowElevation: Dp,
    val borderWidth: Dp,
    val overlayAlphaBoost: Float,
    val enableLens: Boolean,
    val reducedTransparency: Boolean = false,
) {
    val glassEnabled: Boolean
        get() = glassMode != AppearanceGlassMode.NONE && !reducedTransparency

    fun surfaceColor(base: Color): Color =
        base.copy(alpha = if (glassEnabled) surfaceAlpha else 1f)

    fun containerColor(base: Color): Color =
        base.copy(alpha = if (glassEnabled) containerAlpha else 1f)

    fun inputColor(base: Color): Color =
        base.copy(alpha = if (glassEnabled) inputAlpha else 1f)

    fun topBarColor(base: Color): Color =
        base.copy(alpha = if (glassEnabled) topBarAlpha else 1f)

    fun dialogColor(base: Color): Color =
        base.copy(alpha = if (glassEnabled) dialogAlpha else 1f)

    fun statusBarColor(base: Color): Color =
        base.copy(alpha = if (glassEnabled) statusBarAlpha else 1f)

    fun navigationBarColor(base: Color): Color =
        base.copy(alpha = if (glassEnabled) navigationBarAlpha else 1f)

    /**
     * 把材质透明度写进 Material3 的 ColorScheme。
     *
     * 这样所有直接使用 surface / surfaceVariant / surfaceContainer* 的页面和组件
     * 都会跟随预设变化，不用逐页改颜色。玻璃组件仍可通过 [appearanceGlass] 叠加
     * 模糊、边缘高光和阴影。
     */
    fun applyTo(scheme: ColorScheme): ColorScheme {
        if (!glassEnabled) {
            return scheme
        }

        return scheme.copy(
            background = scheme.background.copy(alpha = 0f),
            surface = surfaceColor(scheme.surface),
            surfaceVariant = scheme.surfaceVariant.copy(alpha = surfaceAlpha * 0.92f),
            surfaceContainerLowest =
                scheme.surfaceContainerLowest.copy(alpha = containerAlpha * 0.78f),
            surfaceContainerLow =
                scheme.surfaceContainerLow.copy(alpha = containerAlpha * 0.84f),
            surfaceContainer =
                scheme.surfaceContainer.copy(alpha = containerAlpha * 0.9f),
            surfaceContainerHigh =
                scheme.surfaceContainerHigh.copy(alpha = containerAlpha * 0.94f),
            surfaceContainerHighest =
                scheme.surfaceContainerHighest.copy(alpha = containerAlpha),
        )
    }

    companion object {
        const val DEFAULT_ID = "default"
        const val FROSTED_ID = "frosted"
        const val CLEAR_ID = "clear"

        val Default =
            AppearanceMaterial(
                id = DEFAULT_ID,
                glassMode = AppearanceGlassMode.NONE,
                surfaceAlpha = 1f,
                containerAlpha = 1f,
                inputAlpha = 1f,
                topBarAlpha = 1f,
                dialogAlpha = 1f,
                statusBarAlpha = 1f,
                navigationBarAlpha = 1f,
                blurRadius = 0.dp,
                shadowElevation = 0.dp,
                borderWidth = 0.dp,
                overlayAlphaBoost = 0f,
                enableLens = false,
            )

        val Frosted =
            AppearanceMaterial(
                id = FROSTED_ID,
                glassMode = AppearanceGlassMode.WATER,
                surfaceAlpha = 0.84f,
                containerAlpha = 0.76f,
                inputAlpha = 0.72f,
                topBarAlpha = 0.68f,
                dialogAlpha = 0.88f,
                statusBarAlpha = 0.55f,
                navigationBarAlpha = 0.55f,
                blurRadius = 20.dp,
                shadowElevation = 10.dp,
                borderWidth = 0.8.dp,
                overlayAlphaBoost = 0.04f,
                enableLens = false,
            )

        val Clear =
            AppearanceMaterial(
                id = CLEAR_ID,
                glassMode = AppearanceGlassMode.LIQUID,
                surfaceAlpha = 0.58f,
                containerAlpha = 0.48f,
                inputAlpha = 0.46f,
                topBarAlpha = 0.36f,
                dialogAlpha = 0.7f,
                statusBarAlpha = 0.28f,
                navigationBarAlpha = 0.28f,
                blurRadius = 14.dp,
                shadowElevation = 8.dp,
                borderWidth = 0.6.dp,
                overlayAlphaBoost = 0.08f,
                enableLens = true,
            )

        val Presets: List<AppearanceMaterial> = listOf(Default, Frosted, Clear)

        fun presetFor(id: String?): AppearanceMaterial =
            when (id) {
                FROSTED_ID -> Frosted
                CLEAR_ID -> Clear
                else -> Default
            }

        fun from(snapshot: ThemePreferenceSnapshot): AppearanceMaterial {
            val preset = presetFor(snapshot.appearancePreset)
            if (!snapshot.reduceTransparency) {
                return preset
            }
            return preset.copy(
                glassMode = AppearanceGlassMode.NONE,
                surfaceAlpha = 1f,
                containerAlpha = 1f,
                inputAlpha = 1f,
                topBarAlpha = 1f,
                dialogAlpha = 1f,
                statusBarAlpha = 1f,
                navigationBarAlpha = 1f,
                reducedTransparency = true,
            )
        }
    }
}

val LocalAppearanceMaterial = compositionLocalOf { AppearanceMaterial.Default }

@Composable
fun Modifier.appearanceGlass(
    shape: CornerBasedShape,
    containerColor: Color,
    shadowElevation: Dp,
    borderWidth: Dp,
    blurRadius: Dp,
    overlayAlphaBoost: Float,
    enableLens: Boolean,
): Modifier {
    val material = LocalAppearanceMaterial.current
    if (!material.glassEnabled) {
        return this
    }
    return when (material.glassMode) {
        AppearanceGlassMode.WATER ->
            waterGlass(
                enabled = true,
                shape = shape,
                containerColor = containerColor,
                shadowElevation = shadowElevation,
                borderWidth = borderWidth,
                overlayAlphaBoost = overlayAlphaBoost,
            )
        AppearanceGlassMode.LIQUID ->
            liquidGlass(
                enabled = true,
                shape = shape,
                containerColor = containerColor,
                shadowElevation = shadowElevation,
                borderWidth = borderWidth,
                blurRadius = blurRadius,
                overlayAlphaBoost = overlayAlphaBoost,
                enableLens = enableLens,
            )
        AppearanceGlassMode.NONE -> this
    }
}
