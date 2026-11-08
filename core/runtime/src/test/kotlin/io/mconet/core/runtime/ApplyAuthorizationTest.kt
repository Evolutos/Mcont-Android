// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.SecretValue
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TransportRequest
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeCredentialSource
import io.mconet.testing.FakeTaskProtocolAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks that the selected handler is applied once and the runtime does not read a credential.
 */
class ApplyAuthorizationTest {
    /**
     * Stores the handler's request and leaves the pre-authorization request unchanged.
     */
    @Test
    fun appliesTheSelectedHandlerOnce() {
        val source = FakeCredentialSource(SecretValue.of("credential-token"))
        val handler =
            FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key")) { request, authorization ->
                // The handler reads the credential. The runtime never receives the source.
                assertSame(TestAuthorization, authorization)
                val header =
                    source.getCredential().expose { secret ->
                        HeaderField.of("authorization", "Bearer $secret")
                    }
                TransportRequest(
                    request.method,
                    request.url,
                    request.headers + header,
                    request.query,
                    request.body,
                )
            }
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    options(handler),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        val applied = handler.applications().single()
        // The handler read the credential. The runtime has no credential source of its own.
        assertEquals(1, source.reads())
        assertSame(handler, prepared.authorizationHandler)
        assertSame(prepared.transportRequest, applied.first)
        assertSame(TestAuthorization, applied.second)
        assertNotSame(prepared.transportRequest, prepared.authorizedTransportRequest)
        assertTrue(prepared.transportRequest.headers.none { header -> header.name == "authorization" })
        val authorizedHeader =
            prepared.authorizedTransportRequest.headers.single { header -> header.name == "authorization" }
        assertEquals("Bearer credential-token", authorizedHeader.value)
    }

    /**
     * Hides an unexpected handler failure and does not send.
     */
    @Test
    fun hidesAnUnexpectedFailure() {
        val secret = "credential-secret-value"
        val handler =
            FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key")) { _, _ ->
                // The message is a stand-in for a secret and must not be stored.
                throw IllegalStateException(secret)
            }
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        options(handler),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        // The thrown text can carry a secret, so only the fixed summary is kept.
        assertEquals("authorization_failed", thrown.error.code)
        assertEquals(ErrorCategory.authentication, thrown.error.category)
        assertEquals(InteractionPhase.authorization, thrown.error.phase)
        assertEquals("Authorization could not be applied.", thrown.error.message)
        assertNull(thrown.error.cause)
        assertTrue(!thrown.error.message.contains(secret))
        assertEquals(1, handler.applications().size)
    }

    /**
     * Keeps a handler failure that is already classified.
     */
    @Test
    fun rethrowsAClassifiedHandlerFailure() {
        val error =
            ModelInteractionError(
                code = "service_authentication_failed",
                category = ErrorCategory.authentication,
                phase = InteractionPhase.authorization,
                message = "The credential was rejected.",
            )
        val handler =
            FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key")) { _, _ ->
                // A classified credential failure keeps its own code and phase.
                throw ModelInteractionException(error)
            }
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        options(handler),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertSame(error, thrown.error)
        assertEquals(1, handler.applications().size)
    }

    /**
     * Rejects a returned header that can inject another field and does not copy it.
     */
    @Test
    fun rejectsAHeaderThatSplitsAField() {
        val secret = "header-break-secret"
        val handler =
            FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key")) { request, _ ->
                // NUL in the value would split the field. The secret stays in that value.
                TransportRequest(
                    request.method,
                    request.url,
                    listOf(HeaderField.of("authorization", "Bearer $secret\u0000")),
                    request.query,
                    request.body,
                )
            }
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(),
                        options(handler),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals("invalid_authorization_header_value", thrown.error.code)
        assertEquals(ErrorCategory.authentication, thrown.error.category)
        assertEquals(InteractionPhase.authorization, thrown.error.phase)
        assertEquals("An authorization header must stay inside one field.", thrown.error.message)
        assertTrue(!thrown.error.message.contains(secret))
        assertEquals(1, handler.applications().size)
    }

    /**
     * Rethrows cancellation from the handler.
     */
    @Test
    fun rethrowsCancellation() {
        val handler =
            FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key")) { _, _ ->
                // Cancellation is not an authorization failure.
                throw CancellationException("stop")
            }
        assertFailsWith<CancellationException> {
            runBlocking {
                prepareInteraction(
                    request(),
                    options(handler),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        }
        assertEquals(1, handler.applications().size)
    }

    /**
     * Returns a request whose authorization kind is api-key.
     */
    private fun request(): ModelRequest {
        // The kind matches the handler. This request does not carry a credential source.
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        return ModelRequest(
            target,
            ConversationTask(
                TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            ),
            ServiceAccess(UriValue.parse("https://api.example/v1"), TestAuthorization),
        )
    }

    /**
     * Returns options whose handler is [handler].
     */
    private fun options(handler: FakeAuthorizationHandler): InteractionOptions {
        // The adapter accepts the call. The handler is the only authorization candidate.
        return InteractionOptions(
            components =
                RuntimeComponents(
                    taskProtocolAdapter = supportingAdapter(),
                    authorizationHandlers = listOf(handler),
                ),
        )
    }

    /**
     * Returns an adapter that accepts the call.
     */
    private fun supportingAdapter(): FakeTaskProtocolAdapter {
        // The plan ports match the supplied components. This test does not send.
        return FakeTaskProtocolAdapter(
            supported = true,
            plan =
                ProtocolExecutionPlan(
                    method = "POST",
                    path = "/v1/custom",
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
     * Authorization matched by the test handler.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}
