package com.isycat.cardstudio.riftbound

import com.isycat.cardstudio.kit.editor.CardPrefs
import com.isycat.cardstudio.kit.editor.CardStart
import com.isycat.cardstudio.kit.testing.EditorWindow
import com.isycat.cardstudio.kit.testing.TestProgram
import com.isycat.cardstudio.kit.testing.editorWindow
import com.isycat.cardstudio.riftbound.editor.BuiltScene
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.CardInfo
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Design
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.plugin.RiftboundCards
import com.isycat.cardstudio.riftbound.ui.cardView
import kotlinx.coroutines.runBlocking
import toolkit.files.FilePath
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** Made-up cards that print every kind of field. */
internal object TestCards {
    const val RULES =
        "[Shield 2] (+2 [might] while I'm a defender.)\nWhen I attack, draw a card. If it's a spell, give me +1 [might] this turn."

    /** The game's files, its designs loaded once for all the tests. */
    val game: RiftboundCards by lazy { RiftboundCards().also { runBlocking { it.load() } } }

    val unit = RbCard(
        design = Design(type = CardType.UNIT, domains = listOf(Domain.FURY), champion = true),
        name = "Isycat",
        subtitle = "Ink Archivist",
        energy = "4",
        power = 1,
        might = "4",
        tags = listOf("Ionia", "Isycat"),
        rules = RULES,
        flavor = "\"Every page remembers the hand that turned it.\"",
        info = CardInfo(set = "ISY", number = "007/120", rarity = Rarity.RARE, artist = "isycat"),
    )

    val spell = RbCard(
        design = Design(type = CardType.SPELL, domains = listOf(Domain.CALM, Domain.MIND), signature = true),
        name = "Ink Surge",
        energy = "3",
        power = 2,
        powerDomain = Domain.ANY,
        rules = "[Action] (Play on your turn or in showdowns.)\nChoose one —\n• Draw 2.\n• Give a unit +3 [might] this turn.",
        info = CardInfo(set = "ISY", number = "042/120", rarity = Rarity.EPIC, artist = "isycat"),
    )

    val battlefield = RbCard(
        design = Design(type = CardType.BATTLEFIELD, domains = emptyList()),
        name = "The Ink Plaza",
        rules = "When you hold here, draw a card.",
        info = CardInfo(set = "ISY", number = "110/120", rarity = Rarity.UNCOMMON, artist = "isycat"),
    )

    val equipment = RbCard(
        design = Design(type = CardType.GEAR, domains = listOf(Domain.ORDER), equipment = true),
        name = "Archivist's Quill",
        energy = "2",
        might = "2",
        tags = listOf("Piltover"),
        rules = "When I'm attached to a unit, draw a card.",
        equipment = "[Equip] [1][order]",
        info = CardInfo(set = "ISY", number = "063/120", rarity = Rarity.UNCOMMON, artist = "isycat"),
    )

    val legend = RbCard(
        design = Design(type = CardType.LEGEND, domains = listOf(Domain.FURY, Domain.MIND)),
        name = "Keeper of Pages",
        subtitle = "Isycat",
        tags = listOf("Isycat"),
        rules = "[exhaust]: Draw a card, then put a card from your hand on the bottom of your Main Deck.",
        info = CardInfo(set = "ISY", number = "001/120", rarity = Rarity.RARE, artist = "isycat"),
    )
}

/** This card with a picture, saved in a folder of its own. */
internal fun RbCard.withArt(): RbCard {
    val file: File = Files.createTempDirectory("riftbound-art").resolve("study.png").toFile()
    val image = BufferedImage(750, 1050, BufferedImage.TYPE_INT_ARGB)
    image.createGraphics().apply {
        paint = GradientPaint(0f, 0f, Color(0x2A0E4F), 750f, 1050f, Color(0xF3C6FF))
        fillRect(0, 0, 750, 1050)
        dispose()
    }
    ImageIO.write(image, "png", file)
    return copy(art = listOf(ArtLayer(file.path)))
}

/** The editor of this card, open from a file, in a [program]. */
internal fun RbCard.session(program: TestProgram = TestProgram()): EditorSession {
    val start = CardStart(this, FilePath.of("$name.rbcard"), untitled = false)
    return EditorSession(program, CardPrefs(program.preferences, "riftbound"), start, TestCards.game)
}

/** Runs [test] on this card's editor in a window. */
internal fun RbCard.inEditor(height: Int = 900, opensAt: Int = 1440, test: EditorWindow<RbCard, BuiltScene>.(EditorSession) -> Unit) {
    TestCards.game
    val session = session()
    editorWindow(session, cardView(session), height = height, opensAt = opensAt) { test(session) }
}
