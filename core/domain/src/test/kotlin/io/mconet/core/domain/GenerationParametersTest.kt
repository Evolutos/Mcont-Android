// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Checks that omitted generation controls stay absent.
 */
class GenerationParametersTest {
    /**
     * Leaves every control null when the caller omits them.
     */
    @Test
    fun leavesOmittedControlsAbsent() {
        val parameters = GenerationParameters()

        // Omission is null. It is not zero, one, or an empty stop list.
        assertNull(parameters.temperature)
        assertNull(parameters.topP)
        assertNull(parameters.maxOutputTokens)
        assertNull(parameters.stop)
        assertNull(parameters.seed)
    }

    /**
     * Preserves stop text and a supplied number without rewriting either.
     */
    @Test
    fun keepsSuppliedControlsExactly() {
        val stop = mutableListOf(" \n ", "END")
        val parameters =
            GenerationParameters(
                temperature = -0.0,
                topP = 1.0,
                maxOutputTokens = 1.5,
                stop = stop,
                seed = -5.0,
            )
        stop.clear()

        // The stored numbers and stop text are unchanged, including spaces and a negative zero.
        assertEquals(
            java.lang.Double.doubleToRawLongBits(-0.0),
            java.lang.Double.doubleToRawLongBits(parameters.temperature ?: 0.0),
        )
        assertNotEquals(parameters, GenerationParameters(temperature = 0.0))
        assertEquals(1.5, parameters.maxOutputTokens)
        assertEquals(listOf(" \n ", "END"), parameters.stop)
        assertEquals(-5.0, parameters.seed)
        assertFailsWith<UnsupportedOperationException> {
            addStop(parameters.stop ?: emptyList(), "later")
        }
    }
}

/**
 * Adds [sequence] through the Java list implementation.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addStop(
    stop: List<String>,
    sequence: String,
) {
    // The snapshot is a java.util.List. Its add method is unsupported.
    val platformList = stop as java.util.List<String>
    platformList.add(sequence)
}
