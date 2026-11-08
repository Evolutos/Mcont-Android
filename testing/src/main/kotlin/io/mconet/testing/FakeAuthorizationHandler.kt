// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.TransportRequest

/**
 * Script that returns the request after one authorization description is applied.
 */
private typealias ApplyScript = suspend (TransportRequest, Authorization) -> TransportRequest

/**
 * Handler that records each apply call.
 *
 * [supports] accepts descriptions whose kind equals [acceptedKind]. [apply]
 * records the request and the description, then returns the scripted request.
 * The input request is not modified. This handler does not choose among
 * candidates and does not read a credential itself.
 */
class FakeAuthorizationHandler(
    private val acceptedKind: OpenIdentifier,
    private val onApply: ApplyScript = { request, _ -> request },
) : AuthorizationHandler {
    private val records = mutableListOf<Pair<TransportRequest, Authorization>>()

    /**
     * Identity of this test handler.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "authorization.fake",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Returns the apply calls in order.
     *
     * The list is a copy of the record.
     */
    fun applications(): List<Pair<TransportRequest, Authorization>> {
        // The copy keeps each request with the description that was applied.
        return records.toList()
    }

    /**
     * Returns whether [authorization] has the accepted kind.
     */
    override fun supports(authorization: Authorization): Boolean {
        // Kind comparison is exact, including case.
        return authorization.kind == acceptedKind
    }

    /**
     * Records the call and returns the scripted request.
     */
    override suspend fun apply(
        request: TransportRequest,
        authorization: Authorization,
    ): TransportRequest {
        // The record is written before the script returns. The input request is not edited.
        records += request to authorization
        return onApply(request, authorization)
    }
}
