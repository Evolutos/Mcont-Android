// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.TransportOutcome

/**
 * Transport facts observed for one response, without its body.
 *
 * [outcome] is the transport classification. [statusCode] is the numeric status
 * when the transport reported one, and it is not derived from [outcome].
 * [headers] is an ordered snapshot, including repeated names. This value does
 * not contain the body and does not choose a decoder.
 */
class TransportResponseMetadata private constructor(
    val outcome: TransportOutcome,
    val statusCode: Int?,
    val headers: List<HeaderField>,
) {
    /**
     * Compares the outcome, numeric status, and header snapshot.
     */
    override fun equals(other: Any?): Boolean {
        // A success outcome can still carry any status code the transport reported.
        if (other !is TransportResponseMetadata) {
            return false
        }
        return outcome == other.outcome && statusCode == other.statusCode && headers == other.headers
    }

    /**
     * Hashes the outcome, numeric status, and header snapshot.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(outcome, statusCode, headers)
    }

    /**
     * Returns the outcome, numeric status, and headers.
     */
    override fun toString(): String {
        // The description omits the body because this value does not store one.
        return "TransportResponseMetadata(outcome=$outcome, statusCode=$statusCode, headers=$headers)"
    }

    /**
     * Builds response metadata.
     */
    companion object {
        /**
         * Returns metadata that snapshots [headers].
         *
         * A null [statusCode] means the transport did not report a numeric status.
         * [outcome] is stored as given.
         */
        operator fun invoke(
            outcome: TransportOutcome,
            statusCode: Int? = null,
            headers: List<HeaderField> = emptyList(),
        ): TransportResponseMetadata {
            // copyOf detaches the header list from a list the caller can still modify.
            return TransportResponseMetadata(
                outcome,
                statusCode,
                java.util.List.copyOf(headers),
            )
        }
    }
}
