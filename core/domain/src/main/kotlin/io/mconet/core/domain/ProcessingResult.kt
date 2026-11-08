// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Outcome of one processing stage that either produced a value or a failure.
 *
 * [diagnostics] is always present and may be empty. The list is an unmodifiable
 * snapshot taken at construction, so a caller cannot change the recorded
 * diagnostics afterward. A success carries [Success.value]. A failure carries
 * [Failure.error] and has no success value.
 */
sealed interface ProcessingResult<out T> {
    /**
     * Diagnostics recorded while producing this outcome.
     *
     * The list is a snapshot. An empty list means the stage recorded none.
     */
    val diagnostics: List<Diagnostic>

    /**
     * A stage that produced [value].
     *
     * [diagnostics] may describe warnings that did not prevent the value.
     */
    class Success<T> private constructor(
        val value: T,
        override val diagnostics: List<Diagnostic>,
    ) : ProcessingResult<T> {
        /**
         * Compares the produced value and the diagnostic snapshot.
         */
        override fun equals(other: Any?): Boolean {
            // A failure is never equal to a success, even when its diagnostics match.
            if (other !is Success<*>) {
                return false
            }
            return value == other.value && diagnostics == other.diagnostics
        }

        /**
         * Hashes the produced value and the diagnostic snapshot.
         */
        override fun hashCode(): Int {
            // Both fields that participate in equality contribute to the hash.
            return java.util.Objects.hash(value, diagnostics)
        }

        /**
         * Returns the value and the diagnostic snapshot.
         */
        override fun toString(): String {
            // The text is the stage outcome, not a serialized transport body.
            return "Success(value=$value, diagnostics=$diagnostics)"
        }

        /**
         * Copies a success value and its diagnostics.
         */
        companion object {
            /**
             * Returns a success whose diagnostics are a snapshot of [diagnostics].
             *
             * The diagnostic list defaults to empty.
             */
            operator fun <T> invoke(
                value: T,
                diagnostics: List<Diagnostic> = emptyList(),
            ): Success<T> {
                // copyOf detaches the snapshot from a list the caller can still modify.
                return Success(value, java.util.List.copyOf(diagnostics))
            }
        }
    }

    /**
     * A stage that produced [error] instead of a value.
     *
     * [diagnostics] are the records collected around that failure.
     */
    class Failure private constructor(
        val error: ModelInteractionError,
        override val diagnostics: List<Diagnostic>,
    ) : ProcessingResult<Nothing> {
        /**
         * Compares the failure and the diagnostic snapshot.
         */
        override fun equals(other: Any?): Boolean {
            // Success is a different outcome and cannot compare equal.
            if (other !is Failure) {
                return false
            }
            return error == other.error && diagnostics == other.diagnostics
        }

        /**
         * Hashes the failure and the diagnostic snapshot.
         */
        override fun hashCode(): Int {
            // Both fields that participate in equality contribute to the hash.
            return java.util.Objects.hash(error, diagnostics)
        }

        /**
         * Returns the failure and the diagnostic snapshot.
         */
        override fun toString(): String {
            // Failure.toString uses the error's own string, which omits its cause.
            return "Failure(error=$error, diagnostics=$diagnostics)"
        }

        /**
         * Copies a failure and its diagnostics.
         */
        companion object {
            /**
             * Returns a failure whose diagnostics are a snapshot of [diagnostics].
             *
             * The diagnostic list defaults to empty.
             */
            operator fun invoke(
                error: ModelInteractionError,
                diagnostics: List<Diagnostic> = emptyList(),
            ): Failure {
                // copyOf detaches the snapshot from a list the caller can still modify.
                return Failure(error, java.util.List.copyOf(diagnostics))
            }
        }
    }
}
