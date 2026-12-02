package com.ai.assistance.operit.ui.features.settings.screens.theme

import androidx.compose.material3.CardColors
import androidx.compose.runtime.Composable

@Composable
internal fun ThemeSettingsInterfaceTab(
    shared: ThemeSettingsShared,
    cardColors: CardColors,
) {
    ThemeSettingsAppearanceSection(
        shared = shared,
        cardColors = cardColors,
    )
}