// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.ModelRequest
import io.mconet.core.spi.AuthorizationHandler
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.TransportRequest

/**
 * Values produced after the snapshot and before the prepared interaction is returned.
 *
 * [transportRequest] is the request published before authorization.
 * [authorizedTransportRequest] is the request returned by the selected handler.
 * The two stay distinct so a later send uses the authorized copy.
 */
internal class PreparedPieces(
    /** Request after image bytes were stored. */
    val materializedRequest: ModelRequest,
    /** Unencoded payload from the validated plan. */
    val protocolPayload: ErasedRuntimeValue,
    /** Bytes produced from [protocolPayload]. */
    val encodedPayload: ImmutableBytes,
    /** Request observed before the handler ran. */
    val transportRequest: TransportRequest,
    /** Handler selected for this call. */
    val authorizationHandler: AuthorizationHandler,
    /** Request returned by [authorizationHandler]. */
    val authorizedTransportRequest: TransportRequest,
)
