package com.isycat.cardstudio.riftbound.model

import com.charleskorn.kaml.SingleLineStringStyle
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlScalar
import com.isycat.cardstudio.kit.card.CardFiles
import com.isycat.cardstudio.kit.io.LocalFile
import com.isycat.cardstudio.kit.io.localFile
import com.isycat.cardstudio.kit.io.readText
import com.isycat.cardstudio.kit.io.writeThroughTemp
import com.isycat.cardstudio.kit.pictures.PictureSources

/**
 * Reads and writes `.rbcard` files: YAML of a [RbCard], with only what differs from the defaults written (the
 * design is always written in full).
 *
 * Because a file leaves defaults out, the defaults are part of the format: a format version's defaults never change.
 * `CardFormatTest` pins every default of the current version against a snapshot. To change a default (or rename or
 * reshape a field), bump [RbCard.CURRENT_VERSION] and add a step to [MIGRATIONS] that rewrites a file of the old
 * version into the new one, writing the old default out where the file relied on it. Only what a design draws for
 * itself ("the design's own" rule text, marks and layout) is meant to change under old files.
 *
 * Pictures are named by their files' whole paths, or web addresses ([PictureSources]).
 */
object CardCodec : PictureSources(), CardFiles<RbCard> {
    private val yaml =
        Yaml(
            configuration =
            YamlConfiguration(
                encodeDefaults = false,
                strictMode = false,
                breakScalarsAt = Int.MAX_VALUE,
                // Quotes only where YAML needs them, so the file reads like the card.
                singleLineStringStyle = SingleLineStringStyle.PlainExceptAmbiguous,
            ),
        )

    override fun encode(card: RbCard): String = yaml.encodeToString(RbCard.serializer(), card.copy(version = RbCard.CURRENT_VERSION))
        // The version is the file's first line even though it's the default, so every file says what it is.
        .let { text -> if (text.startsWith("version:")) text else "version: ${RbCard.CURRENT_VERSION}\n$text" }
        .let { text -> if (text.endsWith("\n")) text else text + "\n" }

    override fun decode(text: String): RbCard {
        // Check the version before the shape, so a file from a newer plugin fails with a clear message, not a parse error.
        val root = runCatching { yaml.parseToYamlNode(text) }.getOrNull() as? YamlMap
        val version = root?.get<YamlScalar>("version")?.toInt()
        requireNotNull(version) { "Not a Riftbound card file: it has no version" }
        require(version <= RbCard.CURRENT_VERSION) {
            "This card was saved by a newer Riftbound plugin (format $version); update the plugin to open it"
        }
        require(version >= 1) { "Not a Riftbound card file: format $version" }
        var card = yaml.decodeFromString(RbCard.serializer(), text)
        for (v in version until RbCard.CURRENT_VERSION) card = MIGRATIONS.getValue(v)(card)
        return card.copy(version = RbCard.CURRENT_VERSION)
    }

    /**
     * How a card of each older format becomes the next one: format n's step takes the card as read and returns what
     * format n + 1 writes for it. There's one format so far; a step that reshapes a field will need to work on the
     * file's tree instead.
     */
    private val MIGRATIONS: Map<Int, (RbCard) -> RbCard> = emptyMap()

    /** [card] with every field written, defaults too: what the current format means by a file that leaves them out. */
    fun encodeWithDefaults(card: RbCard): String = Yaml(
        configuration =
        YamlConfiguration(
            encodeDefaults = true,
            breakScalarsAt = Int.MAX_VALUE,
            singleLineStringStyle = SingleLineStringStyle.PlainExceptAmbiguous,
        ),
    ).encodeToString(RbCard.serializer(), card)

    override fun read(file: LocalFile): RbCard = decode(file.readText())

    /** Writes [card] to [file] through a temporary file beside it, so a failed write never leaves half a card. */
    override fun write(card: RbCard, file: LocalFile) = writeThroughTemp(file, encode(card).encodeToByteArray())

    /** [card] with every picture path that's relative to [cardDir] (written by hand) made whole. */
    override fun withWholePaths(card: RbCard, cardDir: LocalFile): RbCard {
        fun whole(path: String) = if (isFile(path) && !isWhole(path)) localFile(cardDir, path)?.let(::pathFor) ?: path else path
        return card.copy(art = card.art.map { it.copy(source = whole(it.source)) })
    }
}
