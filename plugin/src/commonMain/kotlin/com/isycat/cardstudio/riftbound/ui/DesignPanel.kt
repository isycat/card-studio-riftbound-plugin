package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.ui.ControlHeight
import com.isycat.cardstudio.kit.ui.FieldIconImage
import com.isycat.cardstudio.kit.ui.Hover
import com.isycat.cardstudio.kit.ui.PanelSection
import com.isycat.cardstudio.kit.ui.PickOption
import com.isycat.cardstudio.kit.ui.Picker
import com.isycat.cardstudio.kit.ui.ReloadAllPicturesButton
import com.isycat.cardstudio.kit.ui.SettingHint
import com.isycat.cardstudio.kit.ui.SettingRow
import com.isycat.cardstudio.kit.ui.SwitchSetting
import com.isycat.cardstudio.kit.ui.partArea
import com.isycat.cardstudio.kit.ui.partField
import com.isycat.cardstudio.kit.ui.selectsPart
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Design
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TokenType
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.compose.components.MiddleClickScroll
import com.isycat.compose.components.ScrollHintColumn

/** The left panel: the card's type and domains, then its artwork. Scrolls when the window is short. */
@Composable
fun DesignPanel(session: EditorSession, card: RbCard, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.surface
    ScrollHintColumn(modifier.background(background), fadeColor = background, middleClick = MiddleClickScroll.Drag) {
        PanelSection(Sections.DESIGN, "Design", session.sections) { DesignSection(session, card) }
        HorizontalDivider()
        PanelSection(Sections.ART, "Artwork", session.sections, actions = {
            if (card.art.isNotEmpty()) ReloadAllPicturesButton(session.actions)
        }) { ArtSection(session, card) }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * The card's type, which picks its frame, and what goes with it: a token's kind, the domains its frame is painted in,
 * and whether it's a champion, a signature card or equipment. The rarity, under the bottom line, picks the frame's
 * finish.
 */
@Composable
private fun DesignSection(session: EditorSession, card: RbCard) {
    val design = card.design
    fun set(property: String, change: (Design) -> Design) = session.editor.edit("design:$property") { it.copy(design = change(it.design)) }
    TypeRow(session, design)
    if (design.type == CardType.TOKEN) {
        SettingRow("Token") {
            Picker(
                options = TokenType.entries.map { PickOption(it, it.displayName) },
                selected = design.tokenType,
                onSelect = { v -> set("token") { it.copy(tokenType = v) } },
                modifier = Modifier.weight(1f).selectsPart("frame"),
            )
        }
    }
    if (hasDomains(design.type)) DomainsRow(session, design) { v -> set("domains") { it.copy(domains = v) } }
    if (design.type == CardType.UNIT) {
        SwitchSetting("Champion", design.champion, hint = "The champion's icon, and their title under the name") { v ->
            set("champion") { it.copy(champion = v) }
        }
    }
    if (design.type in SIGNATURE_TYPES) {
        SwitchSetting("Signature", design.signature, hint = "A champion's own card: an epic frame") { v ->
            set("signature") { it.copy(signature = v) }
        }
    }
    if (design.type == CardType.GEAR || (design.type == CardType.TOKEN && design.tokenType == TokenType.GEAR)) {
        SwitchSetting("Equipment", design.equipment, hint = "The band at its foot, with the might it gives") { v ->
            set("equipment") { it.copy(equipment = v) }
        }
    }
    SettingHint("The rarity, under Set and bottom line, picks the frame's finish.")
}

/** The card's type, which picks its frame. */
@Composable
internal fun TypeRow(session: EditorSession, design: Design) {
    SettingRow("Type") {
        Picker(
            options = TYPES,
            selected = design.type,
            onSelect = { v -> session.editor.edit("design:type") { it.copy(design = it.design.copy(type = v)) } },
            modifier = Modifier.weight(1f).partField("frame", "type"),
        )
    }
}

/** Whether a card of [type] is painted in domains: battlefields and tokens aren't. */
private fun hasDomains(type: CardType) = type != CardType.BATTLEFIELD && type != CardType.TOKEN

/**
 * The domains, as their power symbols: clicking one adds it (up to [maxOf] two, one for a rune) or takes it away. The
 * first is the frame's main colour; there's always one.
 */
@Composable
internal fun DomainsRow(session: EditorSession, design: Design, onChange: (List<Domain>) -> Unit) {
    val most = if (design.type == CardType.RUNE) 1 else 2
    SettingRow("Domains") {
        Row(
            Modifier.weight(1f).height(ControlHeight).partArea("domains"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Domain.entries.forEach { domain ->
                DomainToggle(session, domain, domain in design.domains) {
                    val next = when {
                        domain in design.domains -> (design.domains - domain).ifEmpty { design.domains }
                        design.domains.size < most -> design.domains + domain
                        // Full: the newest replaces the second (a rune's only one).
                        else -> design.domains.take(most - 1) + domain
                    }
                    onChange(next)
                }
            }
        }
    }
    val names = design.domains.joinToString(" and ") { it.displayName }
    SettingHint(if (most == 1) "$names. A rune has one domain." else "$names. Up to two; the first is the frame's main colour.")
}

/** A domain's power symbol, bright while the card has the domain and faded while it doesn't; clicking it switches. */
@Composable
private fun DomainToggle(session: EditorSession, domain: Domain, on: Boolean, onClick: () -> Unit) {
    val icon = session.fieldIcons.icon("[${domain.slug}]")
    Hover(domain.displayName) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                .clickable(role = Role.Checkbox, onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand)
                .selectsPart("icons:domains"),
            contentAlignment = Alignment.Center,
        ) {
            icon?.let { FieldIconImage(it, 20.dp, Modifier.alpha(if (on) 1f else OFF_ALPHA)) }
        }
    }
}

private const val OFF_ALPHA = 0.3f

/** The types that can be a champion's signature card. */
private val SIGNATURE_TYPES = setOf(CardType.UNIT, CardType.SPELL, CardType.GEAR)

/** The card types, by what each one's frame is. */
private val TYPES =
    listOf(
        PickOption(CardType.UNIT, "Unit", detail = "Might in the corner"),
        PickOption(CardType.SPELL, "Spell"),
        PickOption(CardType.GEAR, "Gear", detail = "Equipment too"),
        PickOption(CardType.UNIT_GEAR, "Unit gear", detail = "A gear that's a unit as well"),
        PickOption(CardType.LEGEND, "Legend", detail = "A champion's legend"),
        PickOption(CardType.BATTLEFIELD, "Battlefield", detail = "Printed on its side"),
        PickOption(CardType.RUNE, "Rune", detail = "One domain"),
        PickOption(CardType.TOKEN, "Token", detail = "A unit, gear, buff or tracker"),
    )
