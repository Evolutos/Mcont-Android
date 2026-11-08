// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadDecoder

/**
 * Decodes an error body into a JSON value.
 *
 * [decode] uses the same JSON reading as a success body and returns type id
 * `json.value`. This component keeps its own descriptor. It does not classify
 * a provider error or attach the body to a failure.
 */
class JsonErrorPayloadDecoder : PayloadDecoder {
    private val jsonDecoder = JsonSuccessPayloadDecoder()

    /**
     * Identity of the JSON error decoder.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "json-error-payload-decoder",
            version = "1.0.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
            requestTypeId = OpenIdentifier.of("codec.bytes"),
            responseTypeId = OpenIdentifier.of("json.value"),
        )

    /**
     * Returns the JSON value read from [bytes].
     */
    override suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue {
        // The success reader owns the JSON decode. This decoder does not buffer the bytes again.
        return jsonDecoder.decode(bytes)
    }
}
