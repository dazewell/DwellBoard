// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults.default
import helium314.keyboard.latin.utils.*
import helium314.keyboard.latin.utils.LayoutType.Companion.displayNameId
import helium314.keyboard.settings.dialogs.ConfirmationDialog

@Composable
internal fun SecondaryEditor(
    type: LayoutType, initial: String, name: String, validName: Boolean, rename: ((String) -> Unit)?,
    dismiss: () -> Unit, save: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val originalName = rememberSaveable { name }
    val start = remember(initial) { initial.ifBlank { "[[]]" } }
    var text by rememberSaveable { mutableStateOf(start) }
    var raw by rememberSaveable { mutableStateOf(false) }
    var prompt by rememberSaveable { mutableIntStateOf(
        if (start.isLayoutJson()) 0 else R.string.dwell_le_convert
    ) }
    var error by rememberSaveable { mutableIntStateOf(0) }
    val undo = remember { mutableStateListOf<String>() }
    var rawStart by rememberSaveable { mutableStateOf<String?>(null) }
    fun update(next: String) {
        if (next == text) return
        if (undo.size == 20) undo.removeAt(0)
        undo.add(text)
        text = next
        error = 0
    }
    fun close() {
        if (text != start || name != originalName) prompt = R.string.dwell_le_discard else dismiss()
    }
    val rows = remember(text, raw) {
        if (raw) null else runCatching { parseRows(text) }.getOrNull()
    }
    val showJson = raw || rows == null

    Dialog(::close, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(::close)
                    Text(stringResource(type.displayNameId), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(enabled = undo.isNotEmpty() && !showJson, onClick = {
                        text = undo.removeAt(undo.lastIndex)
                        error = 0
                    }) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo)) }
                    Button(enabled = validName, onClick = {
                        if (!validDraft(ctx, type, text)) error =
                            if (type == LayoutType.NUMBER_ROW) R.string.dwell_le_invalid_number else R.string.dwell_le_invalid
                        else {
                            save(text)
                            dismiss()
                        }
                    }) { Text(stringResource(R.string.save)) }
                }
                if (error != 0) Text(stringResource(error), Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (rename == null) Text(name)
                    else OutlinedTextField(name, rename, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(stringResource(R.string.dwell_le_name)) }, isError = !validName,
                        supportingText = if (validName) null else { { Text(stringResource(R.string.name_invalid)) } })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        OutlinedButton(onClick = {
                            if (showJson) {
                                if (runCatching { parseRows(text) }.isFailure) error = R.string.dwell_le_invalid
                                else {
                                    rawStart?.takeIf { it != text }?.let {
                                        if (undo.size == 20) undo.removeAt(0)
                                        undo.add(it)
                                    }
                                    rawStart = null
                                    raw = false
                                    error = 0
                                }
                            } else {
                                rawStart = text
                                raw = true
                            }
                        }) { Text(stringResource(if (showJson) R.string.dwell_le_visual else R.string.dwell_le_json)) }
                        TextButton(onClick = { prompt = R.string.dwell_le_reset_title }) {
                            Text(stringResource(R.string.dwell_le_reset))
                        }
                    }
                    if (showJson) {
                        OutlinedTextField(text, { text = it; error = 0 }, Modifier.fillMaxWidth(),
                            minLines = 10, textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    } else {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Box(Modifier.padding(12.dp)) { LayoutPreview(type, text) }
                        }
                        RowEditor(rows, type) { update(it.render()) }
                    }
                }
            }
        }
    }
    if (prompt != 0) {
        val action = prompt
        ConfirmationDialog(
            onDismissRequest = {
                if (prompt == R.string.dwell_le_convert) dismiss()
                prompt = 0
            },
            title = { Text(stringResource(action)) },
            content = {
                if (action == R.string.dwell_le_convert) Text(stringResource(R.string.dwell_le_convert_info))
                if (action == R.string.dwell_le_reset_title) Text(stringResource(R.string.dwell_le_reset_info))
            },
            onConfirmed = {
                when (action) {
                    R.string.dwell_le_discard -> dismiss()
                    R.string.dwell_le_convert -> text = convertSimple(start).render()
                    else -> {
                        val default = LayoutUtils.getContent(type, type.default, ctx)
                        update(if (default.isLayoutJson()) default else convertSimple(default).render())
                        raw = false
                    }
                }
                prompt = 0
            }
        )
    }
}

@Composable
private fun RowEditor(rows: Rows, type: LayoutType, update: (Rows) -> Unit) {
    val functional = type == LayoutType.FUNCTIONAL
    val maxRows = if (type == LayoutType.NUMBER_ROW) 1 else 8
    val drag = remember { DragSlots() }
    var rowIndex by rememberSaveable { mutableIntStateOf(-1) }
    var keyIndex by rememberSaveable { mutableIntStateOf(-1) }
    var moving by remember(rows) { mutableStateOf<Slot?>(null) }
    val divider = if (functional) rows.splitIndex() else -1
    var deleting by remember(rows) { mutableIntStateOf(-1) }
    if (deleting >= 0) ConfirmationDialog(
        onDismissRequest = { deleting = -1 },
        onConfirmed = { update(rows.filterIndexed { i, _ -> i != deleting }) },
        title = { Text(stringResource(R.string.dwell_le_remove_row)) },
        confirmButtonText = stringResource(R.string.delete)
    )

    fun pick(slot: Slot) {
        val from = moving
        if (from != null) {
            update(rows.move(from, slot))
            moving = null
        } else {
            rowIndex = slot.row
            keyIndex = slot.index
        }
    }
    fun insert(index: Int, top: Boolean) {
        update(rows.toMutableList().apply {
            if (top && divider < 0) add(0, listOf(placeholder))
            add(index, emptyList())
        })
    }
    if (moving != null) {
        TextButton(onClick = { moving = null }) { Text(stringResource(R.string.dwell_le_drop)) }
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dwell_le_help), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        HelpButton(stringResource(R.string.dwell_le_visual), stringResource(
            when (type) {
                LayoutType.FUNCTIONAL -> R.string.dwell_le_help_functional
                LayoutType.NUMBER_ROW -> R.string.dwell_le_help_number
                else -> R.string.dwell_le_help_rows
            }))
    }
    if (functional) {
        Text(stringResource(R.string.dwell_le_top), style = MaterialTheme.typography.titleMedium)
        TextButton(enabled = rows.size < (if (divider < 0) 7 else 8), onClick = { insert(0, true) }) {
            Text(stringResource(R.string.dwell_le_add_row))
        }
    }
    rows.forEachIndexed { r, row ->
        if (functional && r == divider.coerceAtLeast(0)) {
            HorizontalDivider()
            Text(stringResource(R.string.dwell_le_bottom), style = MaterialTheme.typography.titleMedium)
            if (r == divider) return@forEachIndexed
        }
        OutlinedCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dwell_le_row, if (divider in 0..<r) r else r + 1), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge)
                drag.Item(Slot(r, row.size), null) {
                    TextButton(onClick = { pick(Slot(r, row.size)) }) { Text(stringResource(R.string.dwell_le_add_key)) }
                }
                if (moving == null) DeleteButton { deleting = r }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                row.forEachIndexed { i, key ->
                    val slot = Slot(r, i)
                    val fixed = functional && key.anchor
                    drag.Item(slot, if (fixed) null else { target ->
                        update(rows.move(slot, target))
                        moving = null
                    }) {
                        val special = key.kind in selectors
                        Surface(
                            onClick = { pick(slot) }, enabled = !fixed || moving != null,
                            shape = if (fixed) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.medium,
                            color = when {
                                fixed -> MaterialTheme.colorScheme.surfaceVariant
                                special -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Box(Modifier.defaultMinSize(48.dp, 48.dp).padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center) {
                                Text(if (fixed) stringResource(R.string.dwell_le_letters)
                                    else key.caption().ifEmpty { key.value("type") } + (if (special) " ▾" else ""),
                                    maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = rows.size < maxRows, onClick = { insert(rows.size, false) }) {
        Text(stringResource(R.string.dwell_le_add_row))
    }
    val row = rows.getOrNull(rowIndex) ?: return
    val slot = Slot(rowIndex, keyIndex)
    KeySheet(row.getOrNull(keyIndex), { rowIndex = -1 },
        move = { moving = slot; rowIndex = -1 },
        apply = { update(rows.replace(slot, it)); rowIndex = -1 })
}
