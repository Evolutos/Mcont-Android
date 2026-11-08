// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.spi.PayloadDecoder
import io.mconet.core.spi.PayloadEncoder
import io.mconet.core.spi.Transport

/**
 * Encoder, decoders, and transport chosen for one call.
 *
 * Each value is the instance selected for that role. Selection does not encode,
 * decode, or send, and it does not check the plan's ports.
 */
internal class SelectedExecutionComponents(
    /** Encoder for the request payload. */
    val payloadEncoder: PayloadEncoder,
    /** Decoder for a success payload. */
    val successPayloadDecoder: PayloadDecoder,
    /** Decoder for an error payload. */
    val errorPayloadDecoder: PayloadDecoder,
    /** Transport that will send the call. */
    val transport: Transport,
)
