// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.matchesPlannedMediaType

/**
 * Reports whether [mediaType] is JSON for the codec.
 *
 * The check asks the domain matcher for `application/json` and the suffix
 * `json`. A parameter such as charset does not change the answer. A subtype
 * that is only `+json` does not match.
 */
fun isJsonMediaType(mediaType: String): Boolean {
    // The planned type and suffix are fixed. This function does not parse them again.
    return matchesPlannedMediaType(
        actualMediaType = mediaType,
        primaryMediaType = "application/json",
        structuredSuffix = "json",
    )
}
