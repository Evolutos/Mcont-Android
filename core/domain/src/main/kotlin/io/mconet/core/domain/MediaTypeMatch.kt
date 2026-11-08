// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Reports whether [actualMediaType] satisfies a planned media type.
 *
 * Parameters such as `charset` are ignored. Comparison of the type and subtype
 * is case-insensitive. A null or blank [structuredSuffix] accepts only the same
 * type and subtype as [primaryMediaType]. A suffix also accepts the same type
 * whose subtype has a non-empty prefix followed by `+` and that suffix, so
 * `+json` alone is not accepted for suffix `json`. The suffix argument does not
 * include the plus sign. An unparsable type or subtype does not match.
 */
fun matchesPlannedMediaType(
    actualMediaType: String,
    primaryMediaType: String,
    structuredSuffix: String?,
): Boolean {
    // Both sides must expose a type and subtype before either comparison applies.
    val actual = parseTypeAndSubtype(actualMediaType) ?: return false
    val primary = parseTypeAndSubtype(primaryMediaType) ?: return false
    if (actual == primary) {
        return true
    }

    // A missing suffix leaves only the exact type and subtype match above.
    val suffix = structuredSuffix?.trim()?.lowercase().orEmpty()
    if (suffix.isEmpty()) {
        return false
    }

    // The additional form keeps the planned type and adds a non-empty prefix.
    val structuredSubtype = "+$suffix"
    return actual.type == primary.type &&
        actual.subtype.length > structuredSubtype.length &&
        actual.subtype.endsWith(structuredSubtype)
}

/**
 * Type and subtype of one media type, without parameters.
 *
 * Both parts are lowercase. The value is private because callers match media
 * types through [matchesPlannedMediaType].
 */
private data class MediaTypeIdentity(
    val type: String,
    val subtype: String,
)

/**
 * Reads the type and subtype from [value].
 *
 * Leading and trailing space or tab around the type and subtype are skipped.
 * Text after a semicolon is a parameter list and is ignored. Any other trailing
 * text makes the value unusable.
 */
private fun parseTypeAndSubtype(value: String): MediaTypeIdentity? {
    // The type token must be present before the slash.
    var position = skipOptionalWhitespace(value, 0)
    val type = readToken(value, position) ?: return null
    position = type.nextPosition
    if (position >= value.length || value[position] != '/') {
        return null
    }

    // The subtype token starts immediately after the slash.
    position += 1
    val subtype = readToken(value, position) ?: return null
    position = skipOptionalWhitespace(value, subtype.nextPosition)
    if (position != value.length && value[position] != ';') {
        return null
    }
    return MediaTypeIdentity(type.text.lowercase(), subtype.text.lowercase())
}

/**
 * A token and the position of the first character after it.
 */
private data class MediaToken(
    val text: String,
    val nextPosition: Int,
)

/**
 * Reads one non-empty HTTP token starting at [position].
 *
 * The token uses the HTTP token character set. An empty span is not a token.
 */
private fun readToken(
    value: String,
    position: Int,
): MediaToken? {
    // Advance while the character is an ASCII token character.
    var cursor = position
    while (cursor < value.length && isTokenCharacter(value[cursor])) {
        cursor += 1
    }
    if (cursor == position) {
        return null
    }
    return MediaToken(value.substring(position, cursor), cursor)
}

/**
 * Returns the first position at or after [position] that is not space or tab.
 */
private fun skipOptionalWhitespace(
    value: String,
    position: Int,
): Int {
    // Only space and horizontal tab are optional whitespace around a media type.
    var cursor = position
    while (cursor < value.length && (value[cursor] == ' ' || value[cursor] == '\t')) {
        cursor += 1
    }
    return cursor
}

/**
 * Returns whether [character] may appear in an HTTP token.
 */
private fun isTokenCharacter(character: Char): Boolean {
    // The set is the HTTP token production, restricted to one UTF-16 character.
    return character in 'A'..'Z' ||
        character in 'a'..'z' ||
        character in '0'..'9' ||
        character in TOKEN_MARKS
}

/**
 * Non-alphanumeric characters permitted in an HTTP token.
 */
private const val TOKEN_MARKS: String = "!#\$%&'*+-.^_`|~"
