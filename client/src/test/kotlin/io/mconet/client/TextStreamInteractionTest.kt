// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * Checks that a text stream exposes fragments and one assembled output.
 */
class TextStreamInteractionTest {
    /**
     * Reads the fragment texts and the same output instance.
     */
    @Test
    fun exposesFragmentsAndTheAssembledOutput() {
        val output =
            ModelOutput(
                target =
                    ModelTarget(
                        serviceId = OpenIdentifier.of("service.vendor"),
                        protocolId = OpenIdentifier.of("openai.chat.completions"),
                        modelName = "m",
                    ),
                status = OutputStatus.completed,
                text = "ab",
            )
        val interaction = fixedInteraction(listOf("a", "b"), output)
        val texts = runBlocking { interaction.events.map { event -> event.text }.toList() }
        val assembled = runBlocking { interaction.output() }

        // The flow carries the fragments in order. The output is the assembled result.
        assertEquals(listOf("a", "b"), texts)
        assertSame(output, assembled)
        assertEquals("ab", assembled.text)
    }

    /**
     * Returns a stream whose fragments and output are fixed.
     *
     * This double only shows the interface. It does not share one execution.
     */
    private fun fixedInteraction(
        fragments: List<String>,
        output: ModelOutput,
    ): TextStreamInteraction {
        // The flow emits each supplied fragment once per collection.
        return object : TextStreamInteraction {
            override val events: Flow<TextStreamEvent> = flowOf(*fragments.map(::TextStreamEvent).toTypedArray())

            override suspend fun output(): ModelOutput = output
        }
    }
}
