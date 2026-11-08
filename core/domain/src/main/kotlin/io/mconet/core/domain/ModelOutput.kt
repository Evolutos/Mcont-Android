// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Assembled result of one model interaction.
 *
 * [text] is kept exactly, including the empty string. [finishReason] is the
 * service value when one was reported, and it is not rewritten from [status].
 * [usage] is absent when null. [artifacts] is an ordered snapshot of images
 * included in the result. [assistantToolTurns] lists each choice that requested
 * function calls, in choice order. A zero token count stays zero and is not
 * treated as an omitted count.
 */
class ModelOutput private constructor(
    val target: ModelTarget,
    val status: OutputStatus,
    val text: String,
    val finishReason: OpenIdentifier?,
    val usage: Usage?,
    val artifacts: List<ImageArtifact>,
    val assistantToolTurns: List<AssistantToolTurn>,
) {
    /**
     * Token counts reported by the service.
     *
     * Each count is absent when null. [totalTokens] is the reported total, not
     * a sum of the other counts.
     */
    class Usage(
        val inputTokens: Double? = null,
        val outputTokens: Double? = null,
        val totalTokens: Double? = null,
    ) {
        /**
         * Compares the three counts by their raw bits.
         */
        override fun equals(other: Any?): Boolean {
            // A null count is omitted. Negative zero remains different from zero.
            if (other !is Usage) {
                return false
            }
            return sameCount(inputTokens, other.inputTokens) &&
                sameCount(outputTokens, other.outputTokens) &&
                sameCount(totalTokens, other.totalTokens)
        }

        /**
         * Hashes the raw bits of the three counts.
         */
        override fun hashCode(): Int {
            // Raw bits match the equality rule for each count.
            return java.util.Objects.hash(
                inputTokens?.let(java.lang.Double::doubleToRawLongBits),
                outputTokens?.let(java.lang.Double::doubleToRawLongBits),
                totalTokens?.let(java.lang.Double::doubleToRawLongBits),
            )
        }

        /**
         * Returns the three counts.
         */
        override fun toString(): String {
            // Null shows that a count was omitted.
            return "Usage(inputTokens=$inputTokens, outputTokens=$outputTokens, totalTokens=$totalTokens)"
        }
    }

    /**
     * Compares the target, status, text, reason, usage, images, and tool turns.
     */
    override fun equals(other: Any?): Boolean {
        // The finish reason is compared as stored. Status is a separate field.
        if (other !is ModelOutput) {
            return false
        }
        return target == other.target &&
            status == other.status &&
            text == other.text &&
            finishReason == other.finishReason &&
            usage == other.usage &&
            artifacts == other.artifacts &&
            assistantToolTurns == other.assistantToolTurns
    }

    /**
     * Hashes the target, status, text, reason, usage, images, and tool turns.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(target, status, text, finishReason, usage, artifacts, assistantToolTurns)
    }

    /**
     * Returns the assembled fields.
     */
    override fun toString(): String {
        // The description is the stored result, not a provider payload.
        return "ModelOutput(target=$target, status=$status, text=$text, finishReason=$finishReason, " +
            "usage=$usage, artifacts=$artifacts, assistantToolTurns=$assistantToolTurns)"
    }

    /**
     * Builds one assembled result.
     */
    companion object {
        /**
         * Returns a result that snapshots [artifacts].
         *
         * [text] is not trimmed. A null [finishReason] or [usage] means that
         * fact was not reported. [status] is stored as given and is not derived
         * from [finishReason]. [assistantToolTurns] defaults to no requested calls.
         */
        operator fun invoke(
            target: ModelTarget,
            status: OutputStatus,
            text: String,
            finishReason: OpenIdentifier? = null,
            usage: Usage? = null,
            artifacts: List<ImageArtifact> = emptyList(),
            assistantToolTurns: List<AssistantToolTurn> = emptyList(),
        ): ModelOutput {
            // copyOf detaches both lists from lists the caller can still modify.
            return ModelOutput(
                target,
                status,
                text,
                finishReason,
                usage,
                java.util.List.copyOf(artifacts),
                java.util.List.copyOf(assistantToolTurns),
            )
        }
    }
}

/**
 * Returns whether two optional counts are both absent or have the same raw bits.
 */
private fun sameCount(
    left: Double?,
    right: Double?,
): Boolean {
    // Absence matches only absence. Raw bits distinguish negative zero from zero.
    if (left == null || right == null) {
        return left == null && right == null
    }
    return java.lang.Double.doubleToRawLongBits(left) == java.lang.Double.doubleToRawLongBits(right)
}
