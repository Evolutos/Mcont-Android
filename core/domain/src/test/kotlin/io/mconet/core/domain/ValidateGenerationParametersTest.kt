// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Checks generation-parameter acceptance and rejection.
 */
class ValidateGenerationParametersTest {
    /**
     * Accepts no node, one empty node, and the inclusive legal boundaries.
     */
    @Test
    fun acceptsOmissionAndLegalBoundaries() {
        val legal =
            GenerationParameters(
                temperature = Double.MAX_VALUE,
                topP = 0.0,
                maxOutputTokens = 9007199254740991.0,
                stop = listOf(" \n ", "END", "END"),
                seed = -9007199254740991.0,
            )

        val omitted = validateGenerationParameters(emptyList())
        val emptyNode = validateGenerationParameters(listOf(GenerationParameters()))
        val accepted = validateGenerationParameters(listOf(legal))

        // No node is a null success. A present node keeps its values, including a large temperature.
        assertNull(assertIs<ProcessingResult.Success<GenerationParameters?>>(omitted).value)
        assertEquals(GenerationParameters(), assertIs<ProcessingResult.Success<GenerationParameters?>>(emptyNode).value)
        assertEquals(legal, assertIs<ProcessingResult.Success<GenerationParameters?>>(accepted).value)
    }

    /**
     * Rejects a second node before inspecting either node's fields.
     */
    @Test
    fun rejectsTwoNodes() {
        val result =
            validateGenerationParameters(
                listOf(
                    GenerationParameters(temperature = Double.NaN),
                    GenerationParameters(temperature = Double.NaN),
                ),
            )

        // The duplicate failure wins even though each temperature would also be illegal.
        val error = assertIs<ProcessingResult.Failure>(result).error
        assertEquals(ModelInteractionErrorCodes.DUPLICATE_GENERATION_PARAMETERS, error.code)
        assertEquals(InteractionPhase.validation, error.phase)
    }

    /**
     * Rejects temperatures and top-p values outside the domain rules.
     */
    @Test
    fun rejectsIllegalTemperatureAndTopP() {
        assertEquals(
            "temperature_out_of_range",
            failureCode(GenerationParameters(temperature = -0.0)),
        )
        assertEquals(
            "temperature_out_of_range",
            failureCode(GenerationParameters(temperature = Double.NEGATIVE_INFINITY)),
        )
        assertEquals("top_p_out_of_range", failureCode(GenerationParameters(topP = -0.0)))
        assertEquals("top_p_out_of_range", failureCode(GenerationParameters(topP = 1.000001)))
    }

    /**
     * Rejects token counts, stop lists, and seeds that cannot be kept exactly.
     */
    @Test
    fun rejectsIllegalTokensStopsAndSeeds() {
        assertEquals(
            ModelInteractionErrorCodes.MAX_OUTPUT_TOKENS_OUT_OF_RANGE,
            failureCode(GenerationParameters(maxOutputTokens = 0.0)),
        )
        assertEquals(
            ModelInteractionErrorCodes.MAX_OUTPUT_TOKENS_OUT_OF_RANGE,
            failureCode(GenerationParameters(maxOutputTokens = 1.5)),
        )
        assertEquals(
            ModelInteractionErrorCodes.MAX_OUTPUT_TOKENS_OUT_OF_RANGE,
            failureCode(GenerationParameters(maxOutputTokens = 9007199254740992.0)),
        )
        assertEquals("invalid_stop_sequences", failureCode(GenerationParameters(stop = emptyList())))
        assertEquals("invalid_stop_sequences", failureCode(GenerationParameters(stop = listOf(" ", ""))))
        assertEquals("unsupported_seed", failureCode(GenerationParameters(seed = -0.0)))
        assertEquals("unsupported_seed", failureCode(GenerationParameters(seed = 1.5)))
    }
}

/**
 * Returns the failure code for one parameter node.
 */
private fun failureCode(parameters: GenerationParameters): String? {
    // The helper keeps each rejection assertion on the stable code.
    val result = validateGenerationParameters(listOf(parameters))
    return assertIs<ProcessingResult.Failure>(result).error.code
}
