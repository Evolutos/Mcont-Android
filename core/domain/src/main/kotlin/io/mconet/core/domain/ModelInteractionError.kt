// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Classified failure of one model interaction.
 *
 * The record is not thrown. [code], [category], [phase], and [message] identify
 * the failure. [cause] is present only when the failure wraps a throwable.
 * [toString] omits [cause], so the throwable's own message is not copied into
 * this record's string form.
 */
class ModelInteractionError(
    /** Stable machine-readable failure code. */
    val code: String,
    /** High-level classification of the failure. */
    val category: ErrorCategory,
    /** Stage that produced the failure. */
    val phase: InteractionPhase,
    /** Technical summary for a developer. */
    val message: String,
    /** Original throwable, when the failure wraps one. */
    val cause: Throwable? = null,
) {
    /**
     * Compares the classification fields and the cause reference.
     *
     * Two records with the same code, category, phase, and message are different
     * when their causes are different throwable instances.
     */
    override fun equals(other: Any?): Boolean {
        // The cause uses throwable equality, which follows the throwable instance.
        if (other !is ModelInteractionError) {
            return false
        }
        return code == other.code &&
            category == other.category &&
            phase == other.phase &&
            message == other.message &&
            cause == other.cause
    }

    /**
     * Hashes the same fields that [equals] compares.
     */
    override fun hashCode(): Int {
        // Objects.hash matches the five-field comparison without rendering the cause.
        return java.util.Objects.hash(code, category, phase, message, cause)
    }

    /**
     * Returns the classification without the cause.
     *
     * A cause message can contain caller data, so it stays out of this text.
     */
    override fun toString(): String {
        // The four classification fields are the public identity of the failure.
        return "ModelInteractionError(code=$code, category=$category, phase=$phase, message=$message)"
    }
}
