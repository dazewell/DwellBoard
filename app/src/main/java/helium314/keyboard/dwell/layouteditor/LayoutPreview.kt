// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

import android.content.Context
import android.content.res.Configuration
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import helium314.keyboard.keyboard.*
import helium314.keyboard.keyboard.internal.keyboard_parser.KeyboardParser
import helium314.keyboard.keyboard.internal.keyboard_parser.LocaleKeyboardInfos
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.LayoutType
import helium314.keyboard.latin.utils.LayoutUtilsCustom
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.SubtypeSettings

private fun Context.forLayout(type: LayoutType): Context {
    val orientation = when (type) {
        LayoutType.NUMPAD -> Configuration.ORIENTATION_PORTRAIT
        LayoutType.NUMPAD_LANDSCAPE -> Configuration.ORIENTATION_LANDSCAPE
        else -> return this
    }
    if (resources.configuration.orientation == orientation) return this
    return createConfigurationContext(Configuration().also { it.orientation = orientation })
}

private fun previewParams(ctx: Context, type: LayoutType, language: RichInputMethodSubtype): KeyboardParams {
    val element = when (type) {
        LayoutType.MORE_SYMBOLS -> KeyboardElement.SYMBOLS_SHIFTED
        LayoutType.EMOJI_BOTTOM -> KeyboardElement.EMOJI_BOTTOM_ROW
        LayoutType.CLIPBOARD_BOTTOM -> KeyboardElement.CLIPBOARD_BOTTOM_ROW
        LayoutType.NUMPAD_LANDSCAPE -> KeyboardElement.NUMPAD
        LayoutType.FUNCTIONAL, LayoutType.NUMBER_ROW -> KeyboardElement.ALPHABET
        else -> KeyboardElement.valueOf(type.name)
    }
    val settings = Settings.getValues()
    val info = EditorInfo()
    val id = KeyboardId(element, KeyboardLayoutSet.Params().apply {
        editorInfo = info
        subtype = language
        keyboardWidth = ResourceUtils.getKeyboardWidth(ctx, settings)
        keyboardHeight = ResourceUtils.getKeyboardHeight(ctx.resources, settings)
        settingsValues = settings
        mode = when (element) {
            KeyboardElement.NUMBER -> KeyboardMode.NUMBER
            KeyboardElement.PHONE, KeyboardElement.PHONE_SYMBOLS -> KeyboardMode.PHONE
            else -> KeyboardMode.TEXT
        }
    })
    return KeyboardParams().apply {
        mId = if (type == LayoutType.NUMBER_ROW) id.copy(numberRowEnabled = true).also { it.editorInfo = info } else id
        mAllowRedundantPopupKeys = !settings.mRemoveRedundantPopups
        LocaleKeyboardInfos.addLocaleKeyTextsToParams(ctx, this, settings.mShowMorePopupKeys)
        mPopupKeyOrder.addAll(settings.mPopupKeyOrder)
        mPopupKeyHintOrder.addAll(settings.mPopupKeyHintOrder.filter { it in settings.mPopupKeyOrder })
    }
}

internal fun previewRows(ctx: Context, type: LayoutType, text: String, language: RichInputMethodSubtype) =
    ctx.forLayout(type).let { KeyboardParser(previewParams(it, type, language), it, LayoutDraft(type, text)).parseLayout() }

private fun previewLanguages(ctx: Context, type: LayoutType): List<RichInputMethodSubtype> {
    if (Settings.getValues() == null) Settings.getInstance().loadSettings(ctx)
    KeyboardIconsSet.instance.loadIcons(ctx)
    val enabled = SubtypeSettings.getEnabledSubtypes(true).map { RichInputMethodSubtype.get(it) }
    return enabled.distinctBy { it.locale.language }.take(if (type == LayoutType.FUNCTIONAL) 2 else 1)
        .ifEmpty { listOf(RichInputMethodSubtype.get(null)) }
}

internal fun validDraft(ctx: Context, type: LayoutType, text: String) = runCatching {
    require(text.isLayoutJson())
    val draft = LayoutDraft(type, text)
    val context = ctx.forLayout(type)
    previewLanguages(ctx, type).all { language ->
        val params = previewParams(context, type, language)
        params.readAttributes(context, null)
        validateBranches(text, params)
        if (type == LayoutType.NUMBER_ROW) {
            // Only the first row is used. It must still have keys after optional buttons are disabled.
            val baseline = previewParams(ctx, type, language)
            baseline.mId = params.mId.copy(emojiKeyEnabled = false, languageSwitchKeyEnabled = false,
                dpadKeyEnabled = false, emojiSearchAvailable = false).also { it.editorInfo = params.mId.editorInfo }
            val row = draft.rowsFor(type, baseline)!!.single()
            require(row.any { it.type != helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyType.PLACEHOLDER })
        }
        val rows = draft.rowsFor(type, params)!!.map { row -> row.map { it.toKeyParams(params) } }
        // Functional rows overlay the base keyboard and may disappear entirely under a condition.
        val active = if (type == LayoutType.FUNCTIONAL) rows.filter { it.isNotEmpty() } else rows
        (active.isEmpty() || LayoutUtilsCustom.checkKeys(active)) &&
            previewRows(ctx, type, text, language).isNotEmpty()
    }
}.getOrDefault(false)

@Composable
internal fun LayoutPreview(type: LayoutType, text: String) {
    val ctx = LocalContext.current
    val languages = remember(ctx, type) { previewLanguages(ctx, type) }
    var focused by remember { mutableStateOf<RichInputMethodSubtype?>(null) }
    val visible = focused?.let { listOf(it) } ?: languages
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Share the tallest label's height so wrapped language names keep both grids aligned.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            visible.forEach { language ->
                if (languages.size > 1) {
                    TextButton(modifier = Modifier.weight(1f),
                        onClick = { focused = if (focused == null) language else null }) {
                        Text(if (focused == null) language.locale.displayName + "  ⤢"
                            else stringResource(R.string.dwell_le_compare),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                } else Text(language.locale.displayName, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        PreviewGrids(type, text, visible)
    }
}

@Composable
private fun PreviewGrids(type: LayoutType, text: String, visible: List<RichInputMethodSubtype>) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        visible.forEach { language ->
            val rows = remember(text, language) {
                runCatching { previewRows(ctx, type, text, language) }.getOrNull()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (rows.isNullOrEmpty()) Text(stringResource(R.string.dwell_le_preview_error))
                else rows.forEach { row ->
                    Row(Modifier.fillMaxWidth().height(if (visible.size == 1) 36.dp else 26.dp)) {
                        row.forEach { key ->
                            val width = key.mWidth.takeIf { it.isFinite() && it > 0f } ?: return@forEach
                            val cell = Modifier.weight(width).fillMaxHeight().padding(horizontal = 0.5.dp)
                            if (key.isSpacer) Spacer(cell)
                            else Box(cell.background(
                                when (key.mBackgroundType) {
                                    Key.BACKGROUND_TYPE_ACTION -> MaterialTheme.colorScheme.primaryContainer
                                    Key.BACKGROUND_TYPE_NORMAL -> MaterialTheme.colorScheme.surface
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                }, MaterialTheme.shapes.extraSmall
                            ), contentAlignment = Alignment.Center) {
                                val icon = remember(key.mIconName) {
                                    KeyboardIconsSet.instance.getNewDrawable(key.mIconName, ctx)
                                        ?.toBitmap(48, 48)?.asImageBitmap()
                                }
                                if (icon != null) Icon(icon, key.mIconName, Modifier.size(16.dp))
                                else Text(key.mLabel ?: key.mIconName.orEmpty(), maxLines = 1,
                                    fontSize = if (visible.size == 1) 14.sp else 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
