// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks the default per-image byte ceiling.
 */
class DefaultMaxImageBytesTest {
    /**
     * Requires the default to be 20 MiB and a positive safe integer.
     */
    @Test
    fun storesTwentyMebibytes() {
        // 20 MiB is the fixed default. It must stay exact for JavaScript too.
        assertEquals(20_971_520L, DEFAULT_MAX_IMAGE_BYTES)
        assertTrue(DEFAULT_MAX_IMAGE_BYTES > 0L)
        assertTrue(DEFAULT_MAX_IMAGE_BYTES <= MAX_SAFE_INTEGER)
    }
}

/**
 * Largest integer that JavaScript can represent exactly.
 */
private const val MAX_SAFE_INTEGER: Long = 9_007_199_254_740_991L
