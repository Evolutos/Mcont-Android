// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadDecoder

/**
 * Decodes a success body into a JSON value.
 *
 * [decode] reads strict UTF-8 and one JSON value. The returned type id is
 * `json.value`. A failure does not keep the body. This decoder does not
 * classify a provider response or choose another component.
 */
class JsonSuccessPayloadDecoder : PayloadDecoder {
    /**
     * Identity of the JSON success decoder.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "json-success-payload-decoder",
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
        // UTF-8 is decoded before the text is parsed. Either failure stops the decode.
        val text = decodedText(decodeUtf8(bytes))
        val json = decodedJson(parseJsonValue(text))
        return ErasedRuntimeValue(OpenIdentifier.of("json.value"), json)
    }
}

/**
 * Returns the decoded text, or raises the failure.
 */
private fun decodedText(result: ProcessingResult<String>): String {
    // The failure already omits the body. It is not wrapped in a second message.
    return when (result) {
        is ProcessingResult.Success -> result.value
        is ProcessingResult.Failure -> throw ModelInteractionException(result.error)
    }
}

/**
 * Returns the parsed JSON value, or raises the failure.
 */
private fun decodedJson(result: ProcessingResult<JsonValue>): JsonValue {
    // Negative zero and text that is not JSON use the parse failure unchanged.
    return when (result) {
        is ProcessingResult.Success -> result.value
        is ProcessingResult.Failure -> throw ModelInteractionException(result.error)
    }
}
