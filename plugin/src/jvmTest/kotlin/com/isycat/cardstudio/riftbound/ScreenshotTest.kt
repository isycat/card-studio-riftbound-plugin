package com.isycat.cardstudio.riftbound

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import com.isycat.cardstudio.kit.desktop.GeneratorMicroApp
import com.isycat.cardstudio.kit.desktop.asGeneratorHost
import com.isycat.cardstudio.kit.dev.DevHost
import com.isycat.cardstudio.kit.dev.DevShell
import com.isycat.cardstudio.kit.dev.DevTheme
import com.isycat.cardstudio.kit.ui.PREVIEW_TAG
import com.isycat.cardstudio.kit.ui.rect
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.CardInfo
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Design
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TokenType
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.plugin.RiftboundGenerator
import com.isycat.cardstudio.riftbound.ui.Sections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Tag
import java.awt.AlphaComposite
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlin.test.Test

/**
 * Renders the editor's screens into `build/screenshots`, inside the stand-in for cardSTUDIO, for reviewing how a
 * change looks. Run with `gradlew :plugin:screenshots`; the normal test run skips these.
 */
@Tag("screenshots")
@OptIn(ExperimentalTestApi::class)
class ScreenshotTest {
    private val out = File(System.getProperty("riftbound.screenshotsDir") ?: "build/screenshots").apply { mkdirs() }

    /** A fresh editor in a folder of its own, with cards saved in it to open. */
    class Scene {
        val dir: File = Files.createTempDirectory("riftbound-shots").toFile()
        val host = DevHost(File(dir, "config"))
        val session = EditorSession(host.asGeneratorHost(), scope = CoroutineScope(Dispatchers.Unconfined))
        val app = GeneratorMicroApp(RiftboundGenerator { session })
        val editor get() = session.editor
        val cards = File(dir, "Cards").apply { mkdirs() }
        val archivist = File(cards, "Isycat, Ink Archivist.rbcard")
        val surge = File(cards, "Ink Surge.rbcard")
        val plaza = File(cards, "The Ink Plaza.rbcard")
        val quill = File(cards, "Archivist's Quill.rbcard")
        val legend = File(cards, "Keeper of Pages.rbcard")

        init {
            Art.write(File(cards, "study.png"), Art.COSMIC)
            Art.write(File(cards, "storm.png"), Art.WARM)
            Art.write(File(cards, "plaza.png"), Art.FOREST, landscape = true)
            CardCodec.write(Cards.archivist(File(cards, "study.png")), archivist)
            CardCodec.write(Cards.surge(File(cards, "storm.png")), surge)
            CardCodec.write(Cards.plaza(File(cards, "plaza.png")), plaza)
            CardCodec.write(Cards.quill(File(cards, "storm.png")), quill)
            CardCodec.write(Cards.legend(File(cards, "study.png")), legend)
        }

        fun open(file: File) = check(editor.open(file).isSuccess) { "Couldn't open $file" }
    }

    private fun shoot(
        name: String,
        widthDp: Int = 1400,
        heightDp: Int = 900,
        arrange: Scene.() -> Unit = {},
        act: SkikoComposeUiTest.(Scene) -> Unit = {},
    ) = runSkikoComposeUiTest(Size(widthDp * DENSITY, heightDp * DENSITY), Density(DENSITY)) {
        val scene = Scene().apply(arrange)
        setContent { DevTheme { DevShell(scene.app, scene.host) } }
        settle(scene)
        act(scene)
        settle(scene)
        ImageIO.write(captureToImage().toAwtImage(), "png", File(out, "$name.png"))
    }

    private fun SkikoComposeUiTest.settle(scene: Scene) {
        repeat(SETTLE_ROUNDS) {
            waitForIdle()
            waitUntil(timeoutMillis = SCENE_TIMEOUT_MS) {
                scene.editor.card == null ||
                    (!scene.session.scenes.busy && scene.session.scenes.scene != null)
            }
            Thread.sleep(PAUSE_MS)
            mainClock.advanceTimeBy(ANIMATION_MS)
        }
        waitForIdle()
    }

    /** The field whose text contains [text]. */
    private fun SkikoComposeUiTest.field(text: String): SemanticsNodeInteraction =
        onAllNodes(hasSetTextAction() and hasText(text, substring = true)).onFirst()

    /** Focuses the field holding [whole] with the caret [offset] characters into [at] within it. */
    private fun SkikoComposeUiTest.caret(whole: String, at: String, offset: Int) {
        val node = field(whole.take(FIELD_MATCH))
        node.performScrollTo()
        node.performSemanticsAction(SemanticsActions.RequestFocus)
        node.performTextInputSelection(TextRange(whole.indexOf(at) + offset))
    }

    @Test
    fun `01 start prompt with recent cards`() = shoot("01-start-recent", arrange = {
        editor.prefs.rememberCard(surge)
        editor.prefs.rememberCard(archivist)
    })

    @Test
    fun `02 a champion unit`() = shoot("02-champion-unit", arrange = { open(archivist) })

    @Test
    fun `03 a two-domain signature spell`() = shoot("03-signature-spell", arrange = { open(surge) })

    @Test
    fun `04 a battlefield`() = shoot("04-battlefield", arrange = { open(plaza) })

    @Test
    fun `05 an equipment`() = shoot("05-equipment", arrange = { open(quill) })

    @Test
    fun `06 a legend`() = shoot("06-legend", arrange = { open(legend) })

    @Test
    fun `07 misc expanded`() = shoot("07-misc", arrange = {
        open(archivist)
        session.sections.expand(Sections.MISC)
    }, act = { onNodeWithText("Frame rarity").performScrollTo() })

    @Test
    fun `08 misc text colours and print layers`() = shoot("08-misc-layers", arrange = {
        open(archivist)
        session.sections.expand(Sections.MISC)
        editor.edit { it.copy(layers = mapOf("name" to listOf("Color"))) }
    }, act = { onNodeWithText("Put all of these back to the card's own").performScrollTo() })

    @Test
    fun `09 editing rules, caret outside the icons`() = shoot("09-rules-caret-outside", arrange = { open(archivist) }, act = {
        caret(Cards.ARCHIVIST_RULES, "When I attack", 0)
    })

    @Test
    fun `10 editing rules, caret inside an icon`() = shoot("10-rules-caret-inside", arrange = { open(archivist) }, act = {
        caret(Cards.ARCHIVIST_RULES, "[might]", 2)
    })

    @Test
    fun `11 symbols menu`() = shoot("11-symbols-menu", heightDp = 1000, arrange = { open(archivist) }, act = {
        field(Cards.ARCHIVIST_RULES.take(FIELD_MATCH)).performScrollTo()
        onAllNodes(hasContentDescription("Symbols and keywords")).onFirst().performClick()
    })

    @Test
    fun `12 keyword suggestions`() = shoot("12-keyword-suggestions", arrange = { open(archivist) }, act = {
        val typed = Cards.ARCHIVIST_RULES + "\n[ta"
        val node = field(Cards.ARCHIVIST_RULES.take(FIELD_MATCH))
        node.performScrollTo()
        node.performSemanticsAction(SemanticsActions.RequestFocus)
        node.performTextReplacement(typed)
        node.performTextInputSelection(TextRange(typed.length))
    })

    @Test
    fun `13 a keyword's reminder offered`() = shoot("13-reminder-suggestion", arrange = { open(archivist) }, act = {
        val typed = Cards.ARCHIVIST_RULES + "\n[Assault 2] "
        val node = field(Cards.ARCHIVIST_RULES.take(FIELD_MATCH))
        node.performScrollTo()
        node.performSemanticsAction(SemanticsActions.RequestFocus)
        node.performTextReplacement(typed)
        node.performTextInputSelection(TextRange(typed.length))
    })

    @Test
    fun `14 tag suggestions`() = shoot("14-tag-suggestions", arrange = { open(archivist) }, act = {
        val node = field("Ionia")
        node.performScrollTo()
        node.performSemanticsAction(SemanticsActions.RequestFocus)
        node.performTextReplacement("Ionia, Sh")
        node.performTextInputSelection(TextRange("Ionia, Sh".length))
    })

    @Test
    fun `15 file menu`() = shoot("15-file-menu", arrange = { open(archivist) }, act = {
        onNodeWithContentDescription("File").performClick()
    })

    @Test
    fun `16 unsaved changes`() = shoot("16-unsaved-dialog", arrange = {
        open(archivist)
        editor.edit { it.copy(might = "5") }
        session.actions.newCard()
    })

    @Test
    fun `17 a part picked in the preview, another pointed at`() = shoot("17-preview-picked", arrange = { open(archivist) }, act = { scene ->
        scene.editor.pick("rules")
        waitForIdle()
        val built = scene.session.scenes.scene!!.scene
        val name = scene.session.view.toScreen(built.boundsOf("name")!!)
        onNodeWithTag(PREVIEW_TAG).performMouseInput {
            moveTo(Offset(name.center.x - HOVER_NUDGE, name.center.y))
            moveTo(Offset(name.center.x, name.center.y))
        }
    })

    @Test
    fun `18 a picture picked`() = shoot("18-picture-picked", heightDp = 1000, arrange = {
        open(archivist)
        editor.picked = "art:0"
    })

    @Test
    fun `18b a hidden picture`() = shoot("18b-picture-hidden", heightDp = 1000, arrange = {
        open(archivist)
        editor.edit { card -> card.copy(art = card.art + card.art.first().copy(source = File(cards, "storm.png").path, hidden = true)) }
    })

    @Test
    fun `19 type picker`() = shoot("19-type-picker", arrange = { open(archivist) }, act = {
        onAllNodes(hasText("Unit") and hasClickAction()).onFirst().performClick()
    })

    @Test
    fun `20 a rune and a token`() {
        shoot("20a-rune", arrange = {
            editor.newCard(RbCard(design = Design(type = CardType.RUNE, domains = listOf(Domain.MIND)), name = "Mind Rune"))
        })
        shoot("20b-buff-token", arrange = {
            editor.newCard(
                RbCard(
                    design = Design(type = CardType.TOKEN, domains = emptyList(), tokenType = TokenType.BUFF),
                    name = "Buff",
                    might = "1",
                    rules = "Give a unit +1 [might].",
                ),
            )
        })
    }

    @Test
    fun `21 power picker`() = shoot("21-power-picker", arrange = { open(archivist) }, act = {
        onAllNodes(hasText("Fury") and hasClickAction()).onFirst().performClick()
    })

    /** Clicks the middle of [field]'s box on the card, the way a person clicks the thing they want to change. */
    private fun SkikoComposeUiTest.clickOnCard(scene: Scene, field: String) {
        val box = scene.session.scenes.scene!!.scene.hits.of(field) ?: error("The card doesn't print $field")
        val at = scene.session.view.toScreen(box.rect()).center
        onNodeWithTag(PREVIEW_TAG).performMouseInput {
            moveTo(at)
            press()
            release()
        }
        waitForIdle()
        check(scene.editor.onCard.field == field) { "Clicking $field opened ${scene.editor.onCard.field ?: "nothing"} instead" }
    }

    /** Points at the middle of [field]'s box on the card, as a person does on their way to clicking it. */
    private fun SkikoComposeUiTest.pointAtOnCard(scene: Scene, field: String) {
        val box = scene.session.scenes.scene!!.scene.hits.of(field) ?: error("The card doesn't print $field")
        val at = scene.session.view.toScreen(box.rect()).center
        onNodeWithTag(PREVIEW_TAG).performMouseInput {
            moveTo(Offset(at.x - HOVER_NUDGE, at.y))
            moveTo(at)
        }
    }

    @Test
    fun `22 the name edited where it's printed`() = shoot("22-on-card-name", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "name")
    })

    @Test
    fun `23 the energy edited on the card`() = shoot("23-on-card-energy", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "energy")
    })

    @Test
    fun `24 the tags edited on the card`() = shoot("24-on-card-tags", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "tags")
    })

    @Test
    fun `25 the rules text edited on the card`() = shoot("25-on-card-rules", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "rules")
    })

    @Test
    fun `26 pointing at the flavour text`() = shoot("26-hover-flavour", arrange = { open(archivist) }, act = { scene ->
        pointAtOnCard(scene, "flavor")
    })

    @Test
    fun `27 the power edited on the card`() = shoot("27-on-card-power", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "power")
    })

    @Test
    fun `28 the type edited on the card`() = shoot("28-on-card-type", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "type")
    })

    @Test
    fun `29 the domains edited on the card`() = shoot("29-on-card-domains", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "domains")
    })

    @Test
    fun `30 the bottom line edited on the card`() = shoot("30-on-card-info", arrange = { open(archivist) }, act = { scene ->
        clickOnCard(scene, "info")
    })

    // "We can't click on ... when they are currently empty". Each empty field is clicked where the
    // design puts it, and opens its editor, empty.
    private fun emptied(card: Scene.() -> File = { archivist }, change: (RbCard) -> RbCard): Scene.() -> Unit = {
        open(card())
        editor.edit { change(it) }
    }

    @Test
    fun `31 an empty name edited where it would print`() =
        shoot("31-on-card-empty-name", arrange = emptied { it.copy(name = "") }, act = { clickOnCard(it, "name") })

    @Test
    fun `32 an empty title edited under the name`() =
        shoot("32-on-card-empty-title", arrange = emptied { it.copy(subtitle = "") }, act = { clickOnCard(it, "subtitle") })

    @Test
    fun `33 an empty energy edited in its disc`() =
        shoot("33-on-card-empty-energy", arrange = emptied { it.copy(energy = "") }, act = { clickOnCard(it, "energy") })

    @Test
    fun `34 no power, edited where it would print`() =
        shoot("34-on-card-empty-power", arrange = emptied { it.copy(power = 0) }, act = { clickOnCard(it, "power") })

    @Test
    fun `35 an empty might edited where it would print`() =
        shoot("35-on-card-empty-might", arrange = emptied { it.copy(might = "") }, act = { clickOnCard(it, "might") })

    @Test
    fun `36 no tags, edited after the type`() =
        shoot("36-on-card-empty-tags", arrange = emptied { it.copy(tags = emptyList()) }, act = { clickOnCard(it, "tags") })

    @Test
    fun `37 empty rules text edited in the empty text box`() =
        shoot("37-on-card-empty-rules", arrange = emptied { it.copy(rules = "", flavor = "") }, act = { clickOnCard(it, "rules") })

    @Test
    fun `38 flavour text the card hasn't got, edited at the foot of the text box`() =
        shoot("38-on-card-empty-flavour", arrange = emptied { it.copy(flavor = "") }, act = { clickOnCard(it, "flavor") })

    @Test
    fun `39 an empty equipment cost edited in its band`() = shoot(
        "39-on-card-empty-equipment",
        arrange = emptied({
            quill
        }) { it.copy(equipment = "") },
        act = { clickOnCard(it, "equipment") },
    )

    @Test
    fun `40 an empty bottom line edited where it would print`() = shoot(
        "40-on-card-empty-info",
        arrange = emptied {
            it.copy(info = it.info.copy(set = "", number = "", language = "", artist = "", copyright = ""))
        },
        act = { clickOnCard(it, "info") },
    )

    @Test
    fun `41 the rarity chosen at its mark, not the frame`() =
        shoot("41-on-card-rarity", arrange = { open(archivist) }, act = { clickOnCard(it, "rarity") })

    @Test
    fun `42 a legend's title in the type row edited there, not as a tag`() =
        shoot("42-on-card-row-title", arrange = { open(legend) }, act = { clickOnCard(it, "subtitle") })

    @Test
    fun `43 a legend's empty title edited where the type row would print it`() =
        shoot("43-on-card-empty-row-title", arrange = emptied({ legend }) { it.copy(subtitle = "") }, act = { clickOnCard(it, "subtitle") })

    @Test
    fun `44 a battlefield's upside-down rules edited where they're printed`() = shoot("44-on-card-flipped-rules", arrange = {
        open(plaza)
    }, act = { scene ->
        // The rules are printed twice; the copy for the player across the table is the upper one.
        val flipped = scene.session.scenes.scene!!.scene.hits.fields.filter { it.id == "rules" }.minBy { it.top }
        val at = scene.session.view.toScreen(flipped.rect()).center
        onNodeWithTag(PREVIEW_TAG).performMouseInput { click(at) }
        waitForIdle()
        check(scene.editor.onCard.field == "rules") { "Clicking the upside-down rules opened ${scene.editor.onCard.field ?: "nothing"}" }
    })

    /** Made-up cards, so the screenshots show every kind of field without any real card's words. */
    object Cards {
        const val ARCHIVIST_RULES =
            "[Shield 2] (+2 [might] while I'm a defender.)\nWhen I attack, draw a card. If it's a spell, give me +1 [might] this turn."

        fun archivist(art: File) = RbCard(
            design = Design(type = CardType.UNIT, domains = listOf(Domain.FURY), champion = true),
            name = "Isycat",
            subtitle = "Ink Archivist",
            energy = "4",
            power = 1,
            might = "4",
            tags = listOf("Ionia", "Isycat"),
            rules = ARCHIVIST_RULES,
            flavor = "\"Every page remembers the hand that turned it.\"",
            info = CardInfo(set = "ISY", number = "007/120", rarity = Rarity.RARE, artist = "isycat"),
            art = listOf(ArtLayer(art.absolutePath)),
        )

        fun surge(art: File) = RbCard(
            design = Design(type = CardType.SPELL, domains = listOf(Domain.CALM, Domain.MIND), signature = true),
            name = "Ink Surge",
            energy = "3",
            power = 2,
            powerDomain = Domain.ANY,
            rules = "[Action] (Play on your turn or in showdowns.)\nChoose one —\n• Draw 2.\n• Give a unit +3 [might] this turn.",
            info = CardInfo(set = "ISY", number = "042/120", rarity = Rarity.EPIC, artist = "isycat"),
            art = listOf(ArtLayer(art.absolutePath)),
        )

        fun plaza(art: File) = RbCard(
            design = Design(type = CardType.BATTLEFIELD, domains = emptyList()),
            name = "The Ink Plaza",
            rules = "When you hold here, draw a card.",
            info = CardInfo(set = "ISY", number = "110/120", rarity = Rarity.UNCOMMON, artist = "isycat"),
            art = listOf(ArtLayer(art.absolutePath)),
        )

        fun quill(art: File) = RbCard(
            design = Design(type = CardType.GEAR, domains = listOf(Domain.ORDER), equipment = true),
            name = "Archivist's Quill",
            energy = "2",
            might = "2",
            tags = listOf("Piltover"),
            rules = "When I'm attached to a unit, draw a card.",
            equipment = "[Equip] [1][order]",
            info = CardInfo(set = "ISY", number = "063/120", rarity = Rarity.UNCOMMON, artist = "isycat"),
            art = listOf(ArtLayer(art.absolutePath)),
        )

        fun legend(art: File) = RbCard(
            design = Design(type = CardType.LEGEND, domains = listOf(Domain.FURY, Domain.MIND)),
            name = "Keeper of Pages",
            subtitle = "Isycat",
            tags = listOf("Isycat"),
            rules = "[exhaust]: Draw a card, then put a card from your hand on the bottom of your Main Deck.",
            info = CardInfo(set = "ISY", number = "001/120", rarity = Rarity.RARE, artist = "isycat"),
            art = listOf(ArtLayer(art.absolutePath)),
        )
    }

    /** Made-up artwork, so the screenshots need no pictures of their own. */
    private object Art {
        val COSMIC = listOf(Color(0x2A0E4F), Color(0x7B3FC4), Color(0xF3C6FF))
        val FOREST = listOf(Color(0x0F2A14), Color(0x3F7A3A), Color(0xD8F0B0))
        val WARM = listOf(Color(0x4A2311), Color(0xD9823B), Color(0xFFE8B0))

        fun write(file: File, palette: List<Color>, landscape: Boolean = false) {
            val w = if (landscape) 2100 else 1500
            val h = if (landscape) 1500 else 2100
            val image = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
            image.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                paint = GradientPaint(0f, 0f, palette[0], w.toFloat(), h.toFloat(), palette[1])
                fillRect(0, 0, w, h)
                val random = Random(palette.hashCode())
                composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f)
                repeat(STARS) {
                    color = palette[2]
                    val r = random.nextInt(2, 7)
                    fillOval(random.nextInt(w), random.nextInt(h), r, r)
                }
                composite = AlphaComposite.SrcOver
                val d = minOf(w, h) * 0.84f
                paint =
                    RadialGradientPaint(
                        w / 2f,
                        h * 0.36f,
                        d / 2,
                        floatArrayOf(0f, 0.55f, 1f),
                        arrayOf(palette[2], Color(palette[1].red, palette[1].green, palette[1].blue, 160), Color(0, 0, 0, 0)),
                    )
                fillOval(((w - d) / 2).toInt(), (h * 0.36f - d / 2).toInt(), d.toInt(), d.toInt())
                dispose()
            }
            ImageIO.write(image, "png", file)
        }
    }

    private companion object {
        const val DENSITY = 1.25f
        const val SETTLE_ROUNDS = 3
        const val SCENE_TIMEOUT_MS = 60_000L
        const val ANIMATION_MS = 600L
        const val PAUSE_MS = 150L
        const val STARS = 260
        const val HOVER_NUDGE = 20f
        const val FIELD_MATCH = 20
    }
}
