// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.QueryField
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.TransportResponseMetadata
import io.mconet.testing.FakeAuthorizationHandler
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks that the transport request is built from the validated plan and the encoded body.
 */
class AssembleTransportRequestTest {
    /**
     * Joins the endpoint and path, and keeps query values out of the URL.
     */
    @Test
    fun usesTheValidatedPlanAndTheEncodedBody() {
        val validated = plan(path = "chat/completions")
        val replacement = plan(path = "/ignored")
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = ReplacingAdapter(validated, replacement),
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))),
                            ),
                    ),
                    InteractionMode.unary,
                    componentSources = suppliedComponents(),
                )
            }
        val transportRequest = prepared.transportRequest
        // The ignored path is not the URL. The body is the encoded payload, and the kind is not a header.
        assertEquals("POST", transportRequest.method)
        assertEquals("https://api.example/v1/chat/completions?tenant=a", transportRequest.url.value)
        assertEquals(prepared.encodedPayload, transportRequest.body)
        assertEquals("one", transportRequest.headers[0].value)
        assertEquals("x-trace", transportRequest.headers[0].name)
        assertEquals("content-type", transportRequest.headers[1].name)
        assertEquals("application/custom", transportRequest.headers[1].value)
        assertEquals("version", transportRequest.query.single().name)
        assertEquals("1", transportRequest.query.single().value)
        assertTrue(!transportRequest.url.value.contains("version=1"))
        assertTrue(transportRequest.headers.none { header -> header.value.contains("api-key") })
    }

    /**
     * Returns a request whose access has an endpoint query, one header, and one query field.
     */
    private fun request(): ModelRequest {
        // The endpoint query stays on the URL. The access query stays in the query collection.
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        val access =
            ServiceAccess(
                endpoint = UriValue.parse("https://api.example/v1/?tenant=a"),
                authorization = TestAuthorization,
                headers =
                    listOf(
                        HeaderField.of("X-Trace", "one"),
                        HeaderField.of("Content-Type", "text/plain"),
                    ),
                query = listOf(QueryField.of("version", "1")),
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
     * Returns a plan with the given operation path.
     */
    private fun plan(path: String): ProtocolExecutionPlan {
        // The media type replaces a caller Content-Type. The body is not signed here.
        return ProtocolExecutionPlan(
            method = "POST",
            path = path,
            primaryMediaType = "application/custom",
            structuredSuffix = null,
            requestTypeId = OpenIdentifier.of("protocol.request"),
            successTypeId = OpenIdentifier.of("protocol.response"),
            errorTypeId = OpenIdentifier.of("protocol.error"),
            capabilities = emptySet(),
            bodySigningMode = "none",
        )
    }

    /**
     * Authorization present so access resolution succeeds. It is not a header.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}

/**
 * Adapter that plans [validated] and returns a different plan from buildRequest.
 */
private class ReplacingAdapter(
    private val validated: ProtocolExecutionPlan,
    private val replacement: ProtocolExecutionPlan,
) : TaskProtocolAdapter {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "adapter.replacing",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Accepts the call so the transport request can be built.
     */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean {
        // Direct selection uses this flag. The target is not matched to a protocol.
        return true
    }

    /**
     * Returns the validated plan.
     */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // This instance is the plan the transport URL must use.
        return ProcessingResult.Success(validated)
    }

    /**
     * Returns a payload paired with a plan the runtime must ignore.
     */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // The replacement path must not become the transport URL.
        return ProcessingResult.Success(
            ProtocolRequestPlan(ErasedRuntimeValue(plan.requestTypeId, "payload"), replacement),
        )
    }

    /**
     * Returns an unused parse.
     */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // Assembling a request does not parse a response.
        return ProcessingResult.Success(ParsedTaskResponse(""))
    }

    /**
     * Returns an unused error.
     */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError {
        // Assembling a request does not classify a response.
        return ModelInteractionError(
            code = "invalid_response_payload",
            category = ErrorCategory.invalidRequest,
            phase = InteractionPhase.decoding,
            message = "The error payload was not usable.",
        )
    }
}
