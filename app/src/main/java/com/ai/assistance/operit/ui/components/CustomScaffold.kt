package com.ai.assistance.operit.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.ai.assistance.operit.ui.theme.LocalAppearanceMaterial

/**
 * 自定义 Scaffold，自动禁用内容窗口插图以避免系统栏重复边距问题。
 * 外观预设启用后，Scaffold 容器透明，由全局背景和页面组件承载材质。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: FabPosition = FabPosition.End,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentColor: Color = contentColorFor(containerColor),
    content: @Composable (PaddingValues) -> Unit,
) {
    val appearanceMaterial = LocalAppearanceMaterial.current
    val effectiveContainerColor =
        if (appearanceMaterial.glassEnabled) Color.Transparent else containerColor

    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = effectiveContainerColor,
        contentColor = contentColor,
        contentWindowInsets = WindowInsets(0, 0, 0, 0), // 自动禁用内容窗口插图
        content = content,
    )
}