package com.isycat.cardstudio.riftbound.model.importers

import com.isycat.cardstudio.riftbound.model.Markup
import com.isycat.cardstudio.riftbound.model.RbCard
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Reads one source's cards into a [RbCard]. */
interface CardImporter {
    /** Where the card came from, as the editor says it ("Imported from the Riftbound card gallery"). */
    val siteName: String

    /** Whether [text] is one of this source's cards. */
    fun accepts(text: String): Boolean

    /** The card in [text], and the pictures it carried inside it. */
    fun import(text: String): ImportedCard
}

/** A card read from elsewhere, with where it came from and the pictures its file carried, by the names its art uses. */
data class ImportedCard(val card: RbCard, val siteName: String, val images: Map<String, ByteArray> = emptyMap())

/** Every importer, and picking the one a file or a paste needs. */
object CardImporters {
    val all: List<CardImporter> = listOf(OfficialGalleryImporter)

    /** Whether [text] is a card one of the importers reads. */
    fun canImport(text: String): Boolean = all.any { it.accepts(text) }

    /** The card in [text]. Fails with a message naming what it is not. */
    fun import(text: String): ImportedCard {
        val importer = requireNotNull(all.firstOrNull { it.accepts(text) }) { "Not a card from the Riftbound card gallery" }
        return importer.import(text)
    }
}

internal val json = Json { ignoreUnknownKeys = true }

/** [text] as JSON, or null when it isn't. */
internal fun parseJson(text: String): JsonElement? {
    val trimmed = text.trim()
    if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null
    return runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
}

// Lenient readers: the sources write numbers as strings or numbers, and leave unset values null.

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

internal fun JsonObject.strings(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.contentOrNull }.orEmpty()

/** [text] with its symbols and keywords written the editor's way (`[shield 2]` as `[Shield 2]`). */
internal fun symbols(text: String): String = Markup.canonical(text)
