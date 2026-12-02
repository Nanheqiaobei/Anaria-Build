package com.ai.assistance.operit.ui.features.settings.screens.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ai.assistance.operit.R
import com.ai.assistance.operit.ui.theme.AppearanceMaterial

@Composable
internal fun ThemeSettingsAppearanceSection(
    shared: ThemeSettingsShared,
    cardColors: CardColors,
) {
    val values by shared.editorSession.values.collectAsState()
    val selectedPreset = values.string("appearance_preset") ?: AppearanceMaterial.DEFAULT_ID
    val reduceTransparency = values.boolean("reduce_transparency") ?: false

    Text(
        text = stringResource(R.string.theme_appearance_title),
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        text = stringResource(R.string.theme_appearance_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
    )

    AppearanceMaterial.Presets.forEach { preset ->
        val title =
            when (preset.id) {
                AppearanceMaterial.FROSTED_ID -> stringResource(R.string.theme_appearance_frosted)
                AppearanceMaterial.CLEAR_ID -> stringResource(R.string.theme_appearance_clear)
                else -> stringResource(R.string.theme_appearance_default)
            }
        val description =
            when (preset.id) {
                AppearanceMaterial.FROSTED_ID ->
                    stringResource(R.string.theme_appearance_frosted_desc)
                AppearanceMaterial.CLEAR_ID ->
                    stringResource(R.string.theme_appearance_clear_desc)
                else -> stringResource(R.string.theme_appearance_default_desc)
            }
        val selected = selectedPreset == preset.id

        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clickable {
                        shared.editorSession.setString("appearance_preset", preset.id)
                    },
            colors =
                if (selected) {
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                } else {
                    cardColors
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RadioButton(selected = selected, onClick = null)
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Card(modifier = Modifier.fillMaxWidth(), colors = cardColors) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.theme_appearance_reduce_transparency),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.theme_appearance_reduce_transparency_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Switch(
                checked = reduceTransparency,
                onCheckedChange = {
                    shared.editorSession.setBoolean("reduce_transparency", it)
                },
            )
        }
    }

    Text(
        text = stringResource(R.string.theme_appearance_legacy_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}