// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.spi.PayloadDecoder
import io.mconet.core.spi.PayloadEncoder
import io.mconet.core.spi.Transport

/**
 * Integration candidates and SDK defaults for the four single-value roles.
 *
 * Each integration list is one tier. An empty list means that tier was omitted.
 * More than one candidate in a list is a conflict for that role. A null SDK
 * field means the SDK did not supply that role. Interaction and client
 * instances stay on [io.mconet.core.spi.RuntimeComponents] and are not repeated
 * here. This value does not select a reader, an adapter, or an authorization
 * handler.
 */
class ExecutionComponentSources(
    /** Encoders supplied by the integration tier. */
    integrationPayloadEncoders: List<PayloadEncoder> = emptyList(),
    /** Success decoders supplied by the integration tier. */
    integrationSuccessPayloadDecoders: List<PayloadDecoder> = emptyList(),
    /** Error decoders supplied by the integration tier. */
    integrationErrorPayloadDecoders: List<PayloadDecoder> = emptyList(),
    /** Transports supplied by the integration tier. */
    integrationTransports: List<Transport> = emptyList(),
    /** SDK encoder, when the SDK supplies one. */
    val sdkPayloadEncoder: PayloadEncoder? = null,
    /** SDK success decoder, when the SDK supplies one. */
    val sdkSuccessPayloadDecoder: PayloadDecoder? = null,
    /** SDK error decoder, when the SDK supplies one. */
    val sdkErrorPayloadDecoder: PayloadDecoder? = null,
    /** SDK transport, when the SDK supplies one. */
    val sdkTransport: Transport? = null,
) {
    /** Snapshot of the integration encoders. */
    val integrationPayloadEncoders: List<PayloadEncoder> = java.util.List.copyOf(integrationPayloadEncoders)

    /** Snapshot of the integration success decoders. */
    val integrationSuccessPayloadDecoders: List<PayloadDecoder> =
        java.util.List.copyOf(integrationSuccessPayloadDecoders)

    /** Snapshot of the integration error decoders. */
    val integrationErrorPayloadDecoders: List<PayloadDecoder> =
        java.util.List.copyOf(integrationErrorPayloadDecoders)

    /** Snapshot of the integration transports. */
    val integrationTransports: List<Transport> = java.util.List.copyOf(integrationTransports)
}
