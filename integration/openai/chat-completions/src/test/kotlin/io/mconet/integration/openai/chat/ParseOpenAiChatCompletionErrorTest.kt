// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.TransportResponseMetadata
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ParseOpenAiChatCompletionErrorTest {
    @Test
    fun classifiesStatusAndBodyCodesWithoutTheServiceMessage() {
        val unauthorized = parse(401, code = "invalid_api_key")
        val forbidden = parse(403, code = "permission")
        val limited = parse(429, code = "rate_limit_exceeded", retryAfter = "120")
        val filtered = parse(400, code = "content_filter")
        val context = parse(400, code = "context_length_exceeded")
        val server = parse(500, code = "internal_error")
        assertEquals(ErrorCategory.authentication, unauthorized.category)
        assertEquals(ModelInteractionErrorCodes.SERVICE_AUTHENTICATION_FAILED, unauthorized.code)
        assertEquals(ErrorCategory.permission, forbidden.category)
        assertEquals(ErrorCategory.rateLimit, limited.category)
        assertEquals(ErrorCategory.contentFilter, filtered.category)
        assertEquals(ErrorCategory.contextLength, context.category)
        assertEquals(ErrorCategory.modelService, server.category)
        assertFalse(limited.message.contains("120"))
        assertFalse(unauthorized.message.contains("do-not-copy"))
    }
}

private fun parse(
    status: Int,
    code: String,
    retryAfter: String? = null,
) = parseOpenAiChatCompletionError(
    payload =
        ErasedRuntimeValue(
            typeId = OpenIdentifier.of("protocol.openai.chat-error"),
            value =
                JsonValue.ObjectValue.of(
                    listOf(
                        "error" to
                            JsonValue.ObjectValue.of(
                                listOf(
                                    "message" to JsonValue.StringValue("do-not-copy"),
                                    "code" to JsonValue.StringValue(code),
                                ),
                            ),
                    ),
                ),
        ),
    metadata =
        TransportResponseMetadata(
            outcome = TransportOutcome.serviceError,
            statusCode = status,
            headers = retryAfter?.let { listOf(HeaderField.of("Retry-After", it)) } ?: emptyList(),
        ),
)
