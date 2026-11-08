// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.OpenIdentifier

/**
 * Facts read from one service response before they become a model output.
 *
 * [text] is kept exactly. [finishReason] and [usage] are absent when null.
 * [artifacts] is an ordered snapshot of images found in the response. This
 * value has no target and no output status, and it does not map the finish
 * reason onto a status.
 */
class ParsedTaskResponse private constructor(
    val text: String,
    val finishReason: OpenIdentifier?,
    val usage: ModelOutput.Usage?,
    val artifacts: List<ImageArtifact>,
) {
    /**
     * Compares the text, reason, usage, and image snapshot.
     */
    override fun equals(other: Any?): Boolean {
        // Status is not a field, so two parses with the same text can still differ by reason.
        if (other !is ParsedTaskResponse) {
            return false
        }
        return text == other.text &&
            finishReason == other.finishReason &&
            usage == other.usage &&
            artifacts == other.artifacts
    }

    /**
     * Hashes the text, reason, usage, and image snapshot.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(text, finishReason, usage, artifacts)
    }

    /**
     * Returns the parsed text, reason, usage, and images.
     */
    override fun toString(): String {
        // The description is the parsed facts, not an assembled model output.
        return "ParsedTaskResponse(text=$text, finishReason=$finishReason, usage=$usage, artifacts=$artifacts)"
    }

    /**
     * Builds one parsed response.
     */
    companion object {
        /**
         * Returns a parse that snapshots [artifacts] and keeps [text] unchanged.
         *
         * A null [finishReason] or [usage] means the service did not report it.
         * The empty string is legal text.
         */
        operator fun invoke(
            text: String,
            finishReason: OpenIdentifier? = null,
            usage: ModelOutput.Usage? = null,
            artifacts: List<ImageArtifact> = emptyList(),
        ): ParsedTaskResponse {
            // copyOf detaches the image list from a list the caller can still modify.
            return ParsedTaskResponse(
                text,
                finishReason,
                usage,
                java.util.List.copyOf(artifacts),
            )
        }
    }
}
