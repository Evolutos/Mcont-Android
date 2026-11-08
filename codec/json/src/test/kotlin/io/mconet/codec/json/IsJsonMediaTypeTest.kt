// Copyright © 2026 Mcont.

package io.mconet.codec.json

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Checks the JSON media type against the domain matcher.
 */
class IsJsonMediaTypeTest {
    /**
     * Accepts `application/json` and a subtype that ends in `+json`.
     */
    @Test
    fun acceptsJsonTypes() {
        // Parameters are ignored. A non-empty prefix is required before `+json`.
        assertTrue(isJsonMediaType("application/json"))
        assertTrue(isJsonMediaType("application/json; charset=utf-8"))
        assertTrue(isJsonMediaType("application/vnd.api+json"))
    }

    /**
     * Rejects a bare `+json` suffix and a type that is not JSON.
     */
    @Test
    fun rejectsNonJsonTypes() {
        // The suffix alone is not a subtype, and another type is not JSON.
        assertFalse(isJsonMediaType("application/+json"))
        assertFalse(isJsonMediaType("text/plain"))
    }
}
