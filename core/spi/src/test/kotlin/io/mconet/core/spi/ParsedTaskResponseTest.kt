// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.OpenIdentifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Checks parsed response facts without assembling a model output.
 */
class ParsedTaskResponseTest {
    /**
     * Keeps empty text and leaves the reason, usage, and images absent.
     */
    @Test
    fun keepsEmptyTextWithoutOptionalFacts() {
        val parsed = ParsedTaskResponse(text = "")

        // Empty text is a parsed result. No status or target is created from it.
        assertEquals("", parsed.text)
        assertNull(parsed.finishReason)
        assertNull(parsed.usage)
        assertEquals(emptyList(), parsed.artifacts)
        assertEquals(emptyList(), parsed.assistantToolTurns)
    }

    /**
     * Preserves the reason text, a reported zero count, and the image order.
     */
    @Test
    fun keepsTheReasonUsageAndImages() {
        val artifacts =
            mutableListOf(
                ImageArtifact.Inline(
                    OpenIdentifier.of("artifact.photo"),
                    ImmutableBytes.copyOf(byteArrayOf(1)),
                    "image/png",
                ),
            )
        val parsed =
            ParsedTaskResponse(
                text = " 你好 ",
                finishReason = OpenIdentifier.of("stop"),
                usage = ModelOutput.Usage(inputTokens = 0.0),
                artifacts = artifacts,
            )
        artifacts.clear()

        // The reason stays stop. It is not replaced by an output status.
        assertEquals(" 你好 ", parsed.text)
        assertEquals("stop", parsed.finishReason?.value)
        assertEquals(0.0, parsed.usage?.inputTokens)
        assertEquals(1, parsed.artifacts.size)
        assertFailsWith<UnsupportedOperationException> {
            addArtifact(
                parsed.artifacts,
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
