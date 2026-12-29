package com.isycat.cardstudio.riftbound.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.isycat.cardstudio.kit.ui.SettingRow
import com.isycat.cardstudio.kit.ui.SymbolTextField
import com.isycat.cardstudio.kit.ui.partField
import com.isycat.cardstudio.riftbound.editor.RulesSuggestions
import com.isycat.cardstudio.riftbound.editor.TagSuggestions
import com.isycat.cardstudio.riftbound.model.Markup

/**
 * A labelled card text, registered as [part]'s field ([field] when the part has several). With [symbols], its tokens
 * show as the symbols and badges they print as, a button offers them, and typing one offers the names that fit, then
 * a keyword's reminder text.
 */
@Composable
internal fun CardText(
    label: String,
    part: String,
    value: String,
    icons: FieldIcons,
    field: String = part,
    singleLine: Boolean = true,
    symbols: Boolean = true,
    placeholder: String? = null,
    onChange: (String) -> Unit,
) {
    val picker = remember(icons, symbols) { if (symbols) icons.picker() else null }
    val suggest = remember(icons, symbols) {
        if (symbols) { text: String, caret: Int -> RulesSuggestions.at(text, caret) { icons.icon(it)?.painter } } else null
    }
    SettingRow(label) {
        SymbolTextField(
            value,
            onChange,
            icons,
            Markup::parse,
            Modifier.weight(1f).partField(part, field),
            singleLine = singleLine,
            placeholder = placeholder,
            picker = picker,
            suggest = suggest,
        )
    }
}

/**
 * The tags, written with commas between them and offered as they're typed. The text is kept as typed while the field
 * is used (a comma ready for the next tag), and tidied when it's left.
 */
@Composable
internal fun TagsField(tags: List<String>, icons: FieldIcons, onChange: (List<String>) -> Unit) {
    var held by remember { mutableStateOf(TagSuggestions.join(tags)) }
    // An outside change (an undo, another card) replaces what's held.
    if (TagSuggestions.split(held) != tags) held = TagSuggestions.join(tags)
    SettingRow("Tags") {
        SymbolTextField(
            held,
            { v ->
                held = v
                onChange(TagSuggestions.split(v))
            },
            icons,
            Markup::parse,
            Modifier.weight(1f).partField("type:tags", "tags"),
            placeholder = "e.g. Ahri, Ionia",
            suggest = TagSuggestions::at,
            onFocusLost = { held = TagSuggestions.join(tags) },
        )
    }
}
