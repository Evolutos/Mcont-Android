// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks assembled output text, status, finish reason, usage, and images.
 */
class ModelOutputTest {
    /**
     * Stores empty text and leaves the reason, usage, and images absent.
     */
    @Test
    fun storesEmptyTextWithoutOptionalFacts() {
        val output =
            ModelOutput(
                target = sampleTarget(),
                status = OutputStatus.completed,
                text = "",
            )

        // Empty text is a result. Status is not used to invent a finish reason or token counts.
        assertEquals("", output.text)
        assertEquals(OutputStatus.completed, output.status)
        assertNull(output.finishReason)
        assertNull(output.usage)
        assertEquals(emptyList(), output.artifacts)
        assertEquals(emptyList(), output.assistantToolTurns)
    }

    /**
     * Keeps the reported reason, a zero count, and the image snapshot.
     */
    @Test
    fun keepsTheReportedReasonUsageAndImages() {
        val artifacts =
            mutableListOf(
                ImageArtifact.Inline(
                    OpenIdentifier.of("artifact.photo"),
                    ImmutableBytes.copyOf(byteArrayOf(1)),
                    "image/png",
                ),
            )
        val output =
            ModelOutput(
                target = sampleTarget(),
                status = OutputStatus.unknown,
                text = " 你好 ",
                finishReason = OpenIdentifier.of("vendor.custom"),
                usage =
                    ModelOutput.Usage(
                        inputTokens = 0.0,
                        outputTokens = null,
                        totalTokens = -0.0,
                    ),
                artifacts = artifacts,
            )
        artifacts.clear()

        // The custom reason stays custom. Zero input is present, and negative zero is not positive zero.
        assertEquals(" 你好 ", output.text)
        assertEquals("vendor.custom", output.finishReason?.value)
        assertEquals(0.0, output.usage?.inputTokens)
        assertNull(output.usage?.outputTokens)
        assertEquals(
            java.lang.Double.doubleToRawLongBits(-0.0),
            java.lang.Double.doubleToRawLongBits(output.usage?.totalTokens ?: 0.0),
        )
        assertEquals(1, output.artifacts.single().let { artifact -> (artifact as ImageArtifact.Inline).bytes.size })
        assertFailsWith<UnsupportedOperationException> {
            addArtifact(
                output.artifacts,
                ImageArtifact.Inline(
                    OpenIdentifier.of("artifact.other"),
                    ImmutableBytes.EMPTY,
                    "image/png",
                ),
            )
        }
    }
}

/**
 * Returns a target with separate service, protocol, and model name.
 */
private fun sampleTarget(): ModelTarget {
    // The names are distinct so the output test can see that none is inferred.
    return ModelTarget(
        serviceId = OpenIdentifier.of("service.chat"),
        protocolId = OpenIdentifier.of("openai.chat.completions"),
        modelName = "gpt-4",
    )
}

/**
 * Adds [artifact] through the Java list implementation.
 */
@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun addArtifact(
    artifacts: List<ImageArtifact>,
    artifact: ImageArtifact,
) {
    // The snapshot is a java.util.List. Its add method is unsupported.
    val platformList = artifacts as java.util.List<ImageArtifact>
    platformList.add(artifact)
}
