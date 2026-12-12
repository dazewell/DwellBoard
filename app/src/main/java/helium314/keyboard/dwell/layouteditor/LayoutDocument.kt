// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyLabel.convertFlorisLabel
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.PopupSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.SimplePopups
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.TextKeyData
import helium314.keyboard.keyboard.internal.keyboard_parser.LayoutParser
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.latin.utils.LayoutType
import helium314.keyboard.latin.utils.POPUP_KEYS_LAYOUT
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.*

internal typealias Rows = List<List<JsonObject>>

internal val selectors = linkedMapOf(
    "variation_selector" to listOf("default", "email", "uri", "normal", "password", "date", "time", "datetime"),
    "keyboard_state_selector" to listOf("alphabet", "symbols", "languageKeyEnabled", "emojiKeyEnabled",
        "moreSymbols", "dpad", "dpadKeyEnabled", "emojiSearchAvailable", "default"),
    "shift_state_selector" to listOf("unshifted", "shifted", "shiftedManual", "shiftedAutomatic",
        "capsLock", "manualOrLocked", "default"),
    "case_selector" to listOf("lower", "upper"),
    "layout_direction_selector" to listOf("ltr", "rtl"),
)

internal fun JsonObject.value(field: String) = (get(field) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal val JsonObject.kind get() = value("$")
internal val JsonObject.anchor get() = value("type").equals("placeholder", true)
    && (value("width").toFloatOrNull() ?: 0f) == 0f && (value("code").toIntOrNull() ?: 0) == 0
internal val placeholder = buildJsonObject { put("type", "placeholder") }
internal fun keyOf(label: String) = buildJsonObject { put("label", label) }
internal fun JsonObject.patch(field: String, item: JsonElement?) =
    JsonObject(if (item == null) minus(field) else plus(field to item))

internal fun JsonObject.caption(): String {
    val branches = selectors[kind] ?: return value("label").ifBlank { value("code").ifBlank { kind } }
    return branches.firstNotNullOfOrNull { (get(it) as? JsonObject)?.caption() } ?: kind
}

@OptIn(ExperimentalSerializationApi::class)
private val format = Json { allowTrailingComma = true; isLenient = true }

internal fun String.isLayoutJson() = trimStart().let { it.startsWith("[") || it.startsWith("//") }

internal fun parseRows(text: String): Rows {
    val body = text.lineSequence().filterNot { it.startsWith("//") }.joinToString("\n")
    return format.parseToJsonElement(body).jsonArray.map { row -> row.jsonArray.map { it.jsonObject } }
}

internal fun Rows.render() = joinToString(",\n", "[\n", "\n]") {
    it.joinToString(",\n    ", "  [\n    ", "\n  ]")
}

// Simple rows skip compute(). Escape JSON-only aliases until KeySpecParser reads the label.
private fun simpleKey(label: String) = keyOf(
    if (label.convertFlorisLabel() != label || label.startsWith("!string/")) "\\$label" else label
)

internal fun convertSimple(text: String): Rows = LayoutParser.parseSimpleString(text).map { row ->
    row.map { key ->
        val extras = (key.popup as? SimplePopups)?.popupKeys.orEmpty()
        if (extras.isEmpty()) simpleKey(key.label)
        else simpleKey(key.label).patch("popup", buildJsonObject {
            put("relevant", JsonArray(extras.map(::simpleKey)))
        })
    }
}

internal data class Slot(val row: Int, val index: Int)

internal fun Rows.replace(at: Slot, key: JsonObject?): Rows = mapIndexed { r, keys ->
    if (at.row != r) keys else keys.toMutableList().apply {
        if (key == null) removeAt(at.index)
        else if (at.index == size) add(key)
        else set(at.index, key)
    }
}

// Drop slots refer to gaps in the original row, before removing the source.
internal fun Rows.move(from: Slot, to: Slot): Rows {
    val key = this[from.row][from.index]
    val target = if (from.row == to.row && from.index < to.index) to.index - 1 else to.index
    return replace(from, null).mapIndexed { r, row ->
        if (r == to.row) row.toMutableList().apply { add(target, key) } else row
    }
}

internal fun Rows.splitIndex() = indexOfFirst { it.singleOrNull()?.anchor == true }

// A normal keyboard computes just one branch. Validate hidden alternatives too, including
// popup-only codes, before handing the original document to the usual layout checks.
internal fun validateBranches(text: String, params: KeyboardParams) {
    fun checkKey(key: JsonObject, popup: Boolean) {
        val fields = selectors[key.kind]
        if (fields != null) {
            val children = fields.mapNotNull { key[it] as? JsonObject }
            require(children.isNotEmpty())
            children.forEach { checkKey(it, popup) }
            return
        }
        val extras = key["popup"] as? JsonObject
        (extras?.get("main") as? JsonObject)?.let { checkKey(it, true) }
        val others = extras?.get("relevant") as? JsonArray
        require((others?.size ?: 0) + (if (extras?.get("main") is JsonObject) 1 else 0) <= 20)
        others?.forEach { checkKey(it.jsonObject, true) }
        val leaf = LayoutParser.parseJsonString("[[$key]]", false).single().single()
        val data = leaf.compute(params, popup) ?: return
        require(data.width.isFinite() && data.width >= -1f)
        require(data.code <= Character.MAX_CODE_POINT)
        if (popup) {
            // Resolve just this branch through the normal popup parser, including code suffixes
            // and layout directives that are removed before measuring the displayed label.
            val host = TextKeyData(label = "a", popup = PopupSet(main = leaf))
            require(host.toKeyParams(params).mPopupKeys.orEmpty().all { (it.mLabel?.length ?: 0) <= 10 })
        } else require((data.toKeyParams(params).mLabel?.length ?: 0) <= 20)
    }
    if (POPUP_KEYS_LAYOUT !in params.mPopupKeyOrder) params.mPopupKeyOrder.add(POPUP_KEYS_LAYOUT)
    val rows = parseRows(text)
    require(rows.size in 1..8)
    rows.forEach { row ->
        require(row.size in 1..20)
        row.forEach { checkKey(it, false) }
    }
}

class LayoutDraft(private val type: LayoutType, private val text: String) {
    internal fun rowsFor(request: LayoutType, params: KeyboardParams) = when {
        type == request || type in numpads && request in numpads ->
            LayoutParser.parseJsonString(text, false).mapTo(mutableListOf()) { row ->
                row.mapNotNullTo(mutableListOf()) { it.compute(params) }
            }
        else -> null
    }

    private companion object {
        val numpads = setOf(LayoutType.NUMPAD, LayoutType.NUMPAD_LANDSCAPE)
    }
}
