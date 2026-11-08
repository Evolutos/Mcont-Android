// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier

/**
 * Payload carried with its type identity.
 *
 * [typeId] says what [value] represents. [value] stays opaque: this type does
 * not parse it, encode it, or require it to be JSON. A null [value] is a
 * present payload whose content is null. [schemaId] is an optional schema
 * name and is absent when null. The schema text is stored without trimming.
 */
data class ErasedRuntimeValue(
    /** Semantic identity of [value]. */
    val typeId: OpenIdentifier,
    /** Opaque payload. */
    val value: Any?,
    /** Schema identity, when the producer supplied one. */
    val schemaId: String? = null,
)
