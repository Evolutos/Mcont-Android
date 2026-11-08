// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier

/**
 * Planned request that has not been encoded or sent.
 *
 * [method] and [path] are stored as supplied. [primaryMediaType] is the type
 * and subtype the response must match. A null [structuredSuffix] means only
 * that exact type matches; a present suffix is stored without adding a `+`.
 * [requestTypeId], [successTypeId], and [errorTypeId] are three separate
 * ports. [capabilities] is a snapshot. [bodySigningMode] names the signing
 * mode and does not sign a body.
 */
class ProtocolExecutionPlan private constructor(
    val method: String,
    val path: String,
    val primaryMediaType: String,
    val structuredSuffix: String?,
    val requestTypeId: OpenIdentifier,
    val successTypeId: OpenIdentifier,
    val errorTypeId: OpenIdentifier,
    val capabilities: Set<OpenIdentifier>,
    val bodySigningMode: String,
) {
    /**
     * Compares every planned field.
     */
    override fun equals(other: Any?): Boolean {
        // The three type ports are independent, so equal media types do not make them equal.
        if (other !is ProtocolExecutionPlan) {
            return false
        }
        return method == other.method &&
            path == other.path &&
            primaryMediaType == other.primaryMediaType &&
            structuredSuffix == other.structuredSuffix &&
            requestTypeId == other.requestTypeId &&
            successTypeId == other.successTypeId &&
            errorTypeId == other.errorTypeId &&
            capabilities == other.capabilities &&
            bodySigningMode == other.bodySigningMode
    }

    /**
     * Hashes every planned field.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(
            method,
            path,
            primaryMediaType,
            structuredSuffix,
            requestTypeId,
            successTypeId,
            errorTypeId,
            capabilities,
            bodySigningMode,
        )
    }

    /**
     * Returns the planned method, path, media type, ports, capabilities, and signing mode.
     */
    override fun toString(): String {
        // The description is the plan. It is not an encoded request.
        return "ProtocolExecutionPlan(method=$method, path=$path, primaryMediaType=$primaryMediaType, " +
            "structuredSuffix=$structuredSuffix, requestTypeId=$requestTypeId, successTypeId=$successTypeId, " +
            "errorTypeId=$errorTypeId, capabilities=$capabilities, bodySigningMode=$bodySigningMode)"
    }

    /**
     * Builds one execution plan.
     */
    companion object {
        /**
         * Returns a plan that snapshots [capabilities].
         *
         * Strings are not trimmed. A null [structuredSuffix] stays null.
         */
        operator fun invoke(
            method: String,
            path: String,
            primaryMediaType: String,
            structuredSuffix: String?,
            requestTypeId: OpenIdentifier,
            successTypeId: OpenIdentifier,
            errorTypeId: OpenIdentifier,
            capabilities: Set<OpenIdentifier>,
            bodySigningMode: String,
        ): ProtocolExecutionPlan {
            // copyOf detaches the capability set from a set the caller can still modify.
            return ProtocolExecutionPlan(
                method,
                path,
                primaryMediaType,
                structuredSuffix,
                requestTypeId,
                successTypeId,
                errorTypeId,
                java.util.Set.copyOf(capabilities),
                bodySigningMode,
            )
        }
    }
}
