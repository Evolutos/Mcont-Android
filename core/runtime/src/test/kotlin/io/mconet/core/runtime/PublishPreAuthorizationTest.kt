// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.QueryField
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.PayloadEncoder
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeTaskProtocolAdapter
import io.mconet.testing.RecordingMonitor
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks the observation published before authorization.
 */
class PublishPreAuthorizationTest {
    /**
     * Publishes the method and safe headers without secrets, query values, or body bytes.
     */
    @Test
    fun publishesARedactedEventBeforeAuthorization() {
        val monitor = RecordingMonitor()
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val secret = "pre-authorization-secret"
        runBlocking {
            prepareInteraction(
                request(secret),
                InteractionOptions(
                    monitor = monitor,
                    components =
                        RuntimeComponents(
                            taskProtocolAdapter = supportingAdapter(),
                            payloadEncoder = SecretEncoder(secret),
                            authorizationHandlers = listOf(handler),
                        ),
                ),
                InteractionMode.unary,
                componentSources = suppliedComponents(),
            )
        }
        val event = monitor.events().single()
        // The text keeps the destination and the body type. It drops the secret everywhere it was supplied.
        assertEquals("interaction.request.pre_authorization", event.name)
        assertEquals(InteractionPhase.authorization, event.phase)
        assertTrue(event.message.contains("POST https://api.example/v1/chat/completions"))
        assertTrue(event.message.contains("content-type=application/custom"))
        assertTrue(event.message.contains("queryCount=1"))
        assertTrue(event.message.contains("bodyBytes=" + secret.length))
        assertTrue(!event.message.contains(secret))
        assertTrue(!event.message.contains("?"))
        // The event was stored before apply. The handler still runs once afterward.
        assertEquals(1, handler.applications().size)
    }

    /**
     * Returns a request that places [secret] in the URL query, a header, and the query collection.
     */
    private fun request(secret: String): ModelRequest {
        // The authorization description is also present and must not be copied into the event.
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        val access =
            ServiceAccess(
                endpoint = UriValue.parse("https://api.example/v1/?tenant=$secret"),
                authorization = TestAuthorization,
                headers =
                    listOf(
                        HeaderField.of("Authorization", secret),
                        HeaderField.of("Cookie", secret),
                        HeaderField.of("X-Api-Key", secret),
                    ),
                query = listOf(QueryField.of("token", secret)),
            )
        return ModelRequest(
            target,
            ConversationTask(
                TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            ),
            access,
        )
    }

    /**
     * Returns an adapter whose plan path is the chat operation.
     */
    private fun supportingAdapter(): FakeTaskProtocolAdapter {
        // The plan media type is the only header value the event may copy.
        return FakeTaskProtocolAdapter(
            supported = true,
            plan =
                ProtocolExecutionPlan(
                    method = "POST",
                    path = "chat/completions",
                    primaryMediaType = "application/custom",
                    structuredSuffix = null,
                    requestTypeId = OpenIdentifier.of("protocol.request"),
                    successTypeId = OpenIdentifier.of("protocol.response"),
                    errorTypeId = OpenIdentifier.of("protocol.error"),
                    capabilities = emptySet(),
                    bodySigningMode = "none",
                ),
            parsed = ParsedTaskResponse(""),
            failure =
                ModelInteractionError(
                    code = "invalid_response_payload",
                    category = ErrorCategory.invalidRequest,
                    phase = InteractionPhase.decoding,
                    message = "The error payload was not usable.",
                ),
        )
    }

    /**
     * Authorization present so resolution reaches the observation.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}

/**
 * Encoder that returns [secret] as the body bytes.
 */
private class SecretEncoder(
    secret: String,
) : PayloadEncoder {
    private val encoded = secret.encodeToByteArray()
    private val bytes = ImmutableBytes.copyOf(encoded)

    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "encoder.secret",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
            requestTypeId = OpenIdentifier.of("protocol.request"),
        )

    /**
     * Returns the secret bytes without putting them in a message.
     */
    override suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes {
        // The body is encoded for transport. The observation must not copy these bytes.
        return bytes
    }
}
