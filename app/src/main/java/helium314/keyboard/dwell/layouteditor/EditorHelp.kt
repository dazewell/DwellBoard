// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog

internal fun selectorHelp(kind: String) = when (kind) {
    "variation_selector" -> R.string.dwell_le_help_field
    "keyboard_state_selector" -> R.string.dwell_le_help_keyboard
    "shift_state_selector" -> R.string.dwell_le_help_shift
    "case_selector" -> R.string.dwell_le_help_case
    "layout_direction_selector" -> R.string.dwell_le_help_direction
    else -> R.string.dwell_le_help_conditions
}

@Composable
internal fun HelpHeading(title: String, help: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        HelpButton(title, stringResource(help))
    }
}

@Composable
internal fun HelpButton(title: String, message: String) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(painterResource(R.drawable.ic_settings_about), stringResource(R.string.dwell_le_about, title),
            Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
    }
    if (open) ThreeButtonAlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        scrollContent = true,
        content = {
            Text(buildAnnotatedString {
                message.split("\n\n").forEachIndexed { index, paragraph ->
                    if (index > 0) append("\n\n")
                    if ('\n' in paragraph) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                            append(paragraph.substringBefore('\n'))
                        }
                        append("\n")
                    }
                    append(paragraph.substringAfter('\n'))
                }
            })
        },
        cancelButtonText = stringResource(android.R.string.ok),
        onConfirmed = {},
        confirmButtonText = null
    )
}
