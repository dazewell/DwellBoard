// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyType
import helium314.keyboard.keyboard.internal.keyboard_parser.LayoutParser
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.DeleteButton
import helium314.keyboard.latin.utils.toolbarKeyStrings
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.json.*

private val namedKeys = (listOf("shift", "delete", "comma", "period", "space", "action", "language_switch",
    "emoji", "symbol_alpha", "symbol", "alpha", "numpad", "dpad", "com", "zwnj", "ctrl", "alt", "fn",
    "meta", "tab", "esc", "timestamp", "emoji_search", "$$$", "$$$1", "$$$2", "$$$3", "$$$4", "$$$5")
    + toolbarKeyStrings.values).distinct()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KeySheet(original: JsonObject?, dismiss: () -> Unit, move: () -> Unit, apply: (JsonObject?) -> Unit) {
    val start = (original ?: keyOf("")).toString()
    var draft by rememberSaveable { mutableStateOf(start) }
    var error by rememberSaveable { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val key = remember(draft) { Json.parseToJsonElement(draft).jsonObject }
    fun cancel() { if (draft == start) dismiss() else discard = true }
    ModalBottomSheet(onDismissRequest = ::cancel, sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true, confirmValueChange = {
            if (it == SheetValue.Hidden && draft != start) { discard = true; false } else true
        }
    )) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = ::cancel) { Text(stringResource(android.R.string.cancel)) }
            if (original != null) {
                TextButton(onClick = move, enabled = draft == start) { Text(stringResource(R.string.dwell_le_move)) }
                DeleteButton { apply(null) }
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = {
                if (runCatching {
                        LayoutParser.parseJsonString("[[$draft]]", false)
                        require(key.complete())
                    }.isSuccess) apply(key) else error = true
            }) { Text(stringResource(R.string.label_done_key)) }
        }
        if (error) Text(stringResource(R.string.dwell_le_bad_key), Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.error)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyTree(key) { draft = it.toString(); error = false }
        }
    }
    if (discard) ConfirmationDialog({ discard = false }, dismiss, title = { Text(stringResource(R.string.dwell_le_discard)) })
}

private fun JsonObject.complete(): Boolean {
    val fields = selectors[kind]
    if (fields != null) {
        val children = fields.mapNotNull { this[it] as? JsonObject }
        return children.isNotEmpty() && children.all { it.complete() }
    }
    if (value("label").isEmpty() && value("type") != "placeholder" && (value("code").toIntOrNull() ?: 0) == 0) return false
    if (kind == "multi_text_key" && (get("codePoints") as? JsonArray).isNullOrEmpty()) return false
    val popup = this["popup"] as? JsonObject ?: return true
    return popup.entriesList().all { it.complete() }
}

@Composable
private fun KeyTree(key: JsonObject, change: (JsonObject) -> Unit) {
    val fields = selectors[key.kind]
    if (fields == null) {
        if (key.kind.endsWith("_selector")) Text(stringResource(R.string.dwell_le_raw_only))
        else KeyFields(key, change)
        return
    }
    val present = fields.filter { key[it] is JsonObject }
    var selected by rememberSaveable(key.kind) { mutableStateOf(present.firstOrNull().orEmpty()) }
    val branch = selected.takeIf { it in present } ?: present.firstOrNull()
    HelpHeading(stringResource(R.string.dwell_le_when, selectorTitle(key.kind)), selectorHelp(key.kind))
    Column(Modifier.fillMaxWidth().padding(start = 12.dp)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        present.forEach { name ->
            val child = key.getValue(name).jsonObject
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = name == branch, onClick = { selected = name }, modifier = Modifier.weight(1f),
                    label = { Text(branchName(name) + " · " + child.caption(), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                if (present.size > 1 && fields.size > 2) DeleteButton { change(key.patch(name, null)) }
            }
        }
        val available = fields - present.toSet()
        if (available.isNotEmpty()) Choice(stringResource(R.string.dwell_le_branch), "＋", available.map { branchName(it) },
            R.string.dwell_le_help_conditions) {
            selected = available[it]
            change(key.patch(selected, keyOf("")))
        }
        if (branch != null) {
            val child = key.getValue(branch).jsonObject
            TextButton(onClick = { change(child) }) { Text(stringResource(R.string.dwell_le_always, branchName(branch))) }
            HorizontalDivider()
            key(branch) { KeyTree(child) { change(key.patch(branch, it)) } }
        }
    }
}

@Composable
private fun KeyFields(key: JsonObject, change: (JsonObject) -> Unit) {
    var advanced by rememberSaveable { mutableStateOf(false) }
    Picker(key, change)
    val width = key.value("width").toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
    val modes = stringArrayResource(R.array.dwell_le_widths)
    val mode = when { width == 0f -> 0; width > 0 -> 1; width == -1f -> 2; else -> 3 }
    Choice(stringResource(R.string.dwell_le_width), modes[mode], modes.toList(), R.string.dwell_le_help_width) {
        if (it != mode) change(key.patch("width", listOf(null, JsonPrimitive(0.12f), JsonPrimitive(-1), JsonPrimitive(-0.12f))[it]))
    }
    if (mode == 1 || mode == 3) {
        val percent = (abs(width) * 100).roundToInt()
        Text(stringResource(R.string.dwell_le_percent, percent), style = MaterialTheme.typography.labelLarge)
        Slider(value = percent.toFloat(), onValueChange = {
            change(key.patch("width", JsonPrimitive(it.roundToInt() / (if (mode == 1) 100f else -100f))))
        }, valueRange = 1f..(if (mode == 1) 100f else 99f))
    }
    val styles = listOf("") + KeyType.entries.map { it.toString() }
    val labels = stringArrayResource(R.array.dwell_le_styles)
    Choice(stringResource(R.string.dwell_le_style), labels.getOrNull(styles.indexOf(key.value("type"))) ?: key.value("type"),
        labels.toList(), R.string.dwell_le_help_style) { change(key.patch("type", styles[it].takeIf(String::isNotEmpty)?.let(::JsonPrimitive))) }
    Popups(key, advanced, change)
    HorizontalDivider()
    HelpHeading(stringResource(R.string.dwell_le_conditions), R.string.dwell_le_help_conditions)
    selectors.entries.take(if (advanced) 5 else 2).forEach { (kind, fields) ->
        val choices = if (advanced) fields else fields.take(if (kind == "variation_selector") 3 else 4)
        Choice(selectorTitle(kind), stringResource(R.string.dwell_le_any), choices.map { branchName(it) }, selectorHelp(kind)) { index ->
            change(buildJsonObject {
                put("$", kind)
                if (fields.size == 2) fields.forEach { put(it, key) } else put(choices[index], key)
            })
        }
    }
    OutlinedButton(onClick = { advanced = !advanced }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.settings_screen_advanced) + if (advanced) "  −" else "  ＋")
    }
    if (advanced) Advanced(key, change)
}

@Composable
private fun Advanced(key: JsonObject, change: (JsonObject) -> Unit) {
    val kinds = listOf("text_key", "multi_text_key", "auto_text_key")
    val names = stringArrayResource(R.array.dwell_le_kinds)
    Choice(stringResource(R.string.dwell_le_kind), names[kinds.indexOf(key.kind).coerceAtLeast(0)], names.toList(), R.string.dwell_le_help_kind) {
        val next = key.patch("$", JsonPrimitive(kinds[it]))
        change(if (it == 1) next.patch("code", null) else next.patch("codePoints", null))
    }
    if (key.kind == "multi_text_key") {
        val output = buildString {
            (key["codePoints"] as? JsonArray)?.forEach {
                (it as? JsonPrimitive)?.intOrNull?.takeIf(Character::isValidCodePoint)?.let { cp -> appendCodePoint(cp) }
            }
        }
        OutlinedTextField(output, { value ->
            val points = buildJsonArray {
                var offset = 0
                while (offset < value.length) {
                    val cp = value.codePointAt(offset)
                    add(cp)
                    offset += Character.charCount(cp)
                }
            }
            change(key.patch("codePoints", points))
        }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.dwell_le_output)) },
            trailingIcon = { HelpButton(stringResource(R.string.dwell_le_output), stringResource(R.string.dwell_le_help_kind)) })
    } else {
        OutlinedTextField(key.value("code"), { value ->
            val number = value.toIntOrNull()
            if (number != null || value.isEmpty() || value == "-") {
                change(key.patch("code", when {
                    value == "-" -> JsonPrimitive("-")
                    number != null -> JsonPrimitive(number)
                    else -> null
                }))
            }
        }, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            label = { Text(stringResource(R.string.dwell_le_code)) },
            trailingIcon = { HelpButton(stringResource(R.string.dwell_le_code), stringResource(R.string.dwell_le_help_code)) })
    }
    val groups = stringArrayResource(R.array.dwell_le_groups)
    Choice(stringResource(R.string.dwell_le_group), groups.getOrNull((key.value("groupId").toIntOrNull() ?: 0) + 1)
        ?: key.value("groupId"), groups.toList(), R.string.dwell_le_help_group) { change(key.patch("groupId", JsonPrimitive(it - 1))) }
    HelpHeading(stringResource(R.string.dwell_le_flags), R.string.dwell_le_help_flags)
    val explanations = stringArrayResource(R.array.dwell_le_flag_help)
    val flags = key.value("labelFlags").toIntOrNull() ?: 0
    stringArrayResource(R.array.dwell_le_flags).forEachIndexed { i, title ->
        val bit = flagBits[i]
        val mask = when (bit) { in 0x10..0x30 -> 0x30; in 0x40..0x140 -> 0x1c0; else -> bit }
        val checked = flags and mask == bit
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).toggleable(checked) {
                val updated = (flags and mask.inv()) or (if (it) bit else 0)
                change(key.patch("labelFlags", JsonPrimitive(updated)))
            }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked, null)
                Text(title, Modifier.padding(start = 10.dp))
            }
            HelpButton(title, explanations[i])
        }
    }
}

// Same order as dwell_le_flags. Font and text sizing share bits within each group.
private val flagBits = listOf(0x02, 0x04, 0x08, 0x10, 0x20, 0x30, 0x40, 0x80, 0xc0, 0x140,
    0x400, 0x800, 0x4000, 0x8000, 0xc000, 0x10000, 0x20000, 0x40000, 0x80000, 0x100000, 0x40000000)

@Composable
private fun Picker(key: JsonObject, change: (JsonObject) -> Unit) {
    val label = key.value("label")
    val custom = stringResource(R.string.dwell_le_text)
    var typing by rememberSaveable { mutableStateOf(label !in namedKeys) }
    Choice(stringResource(R.string.dwell_le_key), if (typing) custom else label, listOf(custom) + namedKeys, R.string.dwell_le_help_key) {
        typing = it == 0
        if (!typing) change(key.patch("label", JsonPrimitive(namedKeys[it - 1])))
    }
    if (typing) OutlinedTextField(label, { change(key.patch("label", JsonPrimitive(it))) }, Modifier.fillMaxWidth(),
        singleLine = true, label = { Text(stringResource(R.string.dwell_le_label)) })
}

@Composable
private fun Choice(title: String, value: String, choices: List<String>, help: Int, select: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            OutlinedCard(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("▾")
                }
            }
            DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 340.dp)) {
                choices.forEachIndexed { i, label ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; select(i) })
                }
            }
        }
        HelpButton(title, stringResource(help))
    }
}

@Composable
private fun selectorTitle(kind: String) = stringArrayResource(R.array.dwell_le_selectors)[selectors.keys.indexOf(kind)]

@Composable
private fun branchName(field: String) =
    stringArrayResource(R.array.dwell_le_branches)[selectors.values.flatten().distinct().indexOf(field)]

private fun JsonObject.entriesList() = listOfNotNull(get("main") as? JsonObject) +
    (get("relevant") as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

@Composable
private fun Popups(key: JsonObject, advanced: Boolean, change: (JsonObject) -> Unit) {
    val popup = key["popup"] as? JsonObject ?: JsonObject(emptyMap())
    val entries = popup.entriesList()
    val hasMain = popup["main"] is JsonObject
    val drag = remember { DragSlots() }
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    fun save(items: List<JsonObject>, hint: Boolean = hasMain) {
        val relevant = if (hint) items.drop(1) else items
        val result = popup.patch("main", items.firstOrNull()?.takeIf { hint })
            .patch("relevant", relevant.takeIf { it.isNotEmpty() }?.let(::JsonArray))
        change(key.patch("popup", result.takeIf { it.isNotEmpty() }))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dwell_le_popup), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        HelpButton(stringResource(R.string.dwell_le_popup), stringResource(R.string.dwell_le_help_popup))
        TextButton(enabled = entries.size < 20, onClick = {
            editing = entries.size
            save(entries + keyOf(""), entries.isEmpty() || hasMain)
        }) { Text(stringResource(R.string.add)) }
    }
    if (advanced && entries.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(hasMain, { save(entries, it) })
            Text(stringResource(R.string.dwell_le_main))
        }
    }
    entries.forEachIndexed { index, item ->
        drag.Item(Slot(0, index), { target ->
            save(entries.toMutableList().apply { add(target.index, removeAt(index)) })
            editing = -1
        }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_drag_indicator), stringResource(R.string.dwell_le_move))
                TextButton(modifier = Modifier.weight(1f), onClick = { editing = if (editing == index) -1 else index }) {
                    Text(item.caption().ifBlank { stringResource(R.string.dwell_le_label) })
                }
                if (index == 0 && hasMain) Text(stringResource(R.string.dwell_le_hint), color = MaterialTheme.colorScheme.primary)
                else if (advanced) Text(stringResource(R.string.dwell_le_relevant))
                DeleteButton {
                    save(entries.filterIndexed { i, _ -> i != index })
                    editing = -1
                }
            }
        }
        if (editing == index) {
            if (item.kind.endsWith("_selector")) Text(stringResource(R.string.dwell_le_raw_only))
            else key(index) { Picker(item) { next -> save(entries.toMutableList().apply { set(index, next) }) } }
        }
    }
}
