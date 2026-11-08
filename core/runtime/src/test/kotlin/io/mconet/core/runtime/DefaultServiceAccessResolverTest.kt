// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.Diagnostic
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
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
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.ServiceAccessResolver
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeTaskProtocolAdapter
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks four-layer service-access merge and its place in the pipeline.
 *
 * The default resolver is the only merger. An injected resolver replaces it.
 * The merged value is stored beside the request and is not written onto it.
 */
class DefaultServiceAccessResolverTest {
    /**
     * Takes each scalar and the whole authorization from the highest layer that has one.
     */
    @Test
    fun takesTheHighestPresentScalarAndAuthorization() {
        val overrideAuthorization = NamedAuthorization(OpenIdentifier.of("authorization.override"))
        val requestAuthorization = NamedAuthorization(OpenIdentifier.of("authorization.request"))
        val resolved =
            success(
                DefaultServiceAccessResolver().resolve(
                    serviceAccessOverride =
                        ServiceAccess(
                            endpoint = UriValue.absolute("https://override.example/v1"),
                            authorization = overrideAuthorization,
                            apiVersion = "override",
                        ),
                    requestServiceAccess =
                        ServiceAccess(
                            endpoint = UriValue.absolute("https://request.example/v1"),
                            authorization = requestAuthorization,
                            apiVersion = "request",
                            projectId = "request-project",
                        ),
                    defaultServiceAccess = ServiceAccess(tenantId = "client-tenant"),
                    integrationServiceAccess = ServiceAccess(projectId = "integration-project", tenantId = "integration-tenant"),
                ),
            )

        // A higher scalar hides the lower one. A missing higher scalar leaves the lower one in place.
        assertEquals(UriValue.absolute("https://override.example/v1"), resolved.endpoint)
        assertSame(overrideAuthorization, resolved.authorization)
        assertEquals("override", resolved.apiVersion)
        assertEquals("request-project", resolved.projectId)
        assertEquals("client-tenant", resolved.tenantId)
        assertTrue(resolved.headers.isEmpty())
        assertTrue(resolved.query.isEmpty())
        assertTrue(resolved.extensions.members.isEmpty())
    }

    /**
     * Uses one whole collection from the highest non-empty layer.
     */
    @Test
    fun usesTheHighestNonEmptyCollectionWithoutConcatenating() {
        val requestHeader = HeaderField.of("x-request", "request")
        val clientHeader = HeaderField.of("x-client", "client")
        val overrideQuery = QueryField.of("override", "1")
        val requestQuery = QueryField.of("request", "1")
        val requestExtensions = JsonValue.ObjectValue.of(listOf("source" to JsonValue.StringValue("request")))
        val clientExtensions = JsonValue.ObjectValue.of(listOf("source" to JsonValue.StringValue("client")))
        val resolved =
            success(
                DefaultServiceAccessResolver().resolve(
                    serviceAccessOverride =
                        ServiceAccess(
                            endpoint = UriValue.absolute("https://override.example/v1"),
                            authorization = NamedAuthorization(OpenIdentifier.of("authorization.override")),
                            query = listOf(overrideQuery),
                        ),
                    requestServiceAccess =
                        ServiceAccess(
                            headers = listOf(requestHeader),
                            query = listOf(requestQuery),
                            extensions = requestExtensions,
                        ),
                    defaultServiceAccess =
                        ServiceAccess(
                            headers = listOf(clientHeader),
                            extensions = clientExtensions,
                        ),
                    integrationServiceAccess = null,
                ),
            )

        // Empty headers on the override do not hide the request header, and the client header is not appended.
        assertEquals(listOf(requestHeader), resolved.headers)
        assertEquals(listOf(overrideQuery), resolved.query)
        assertSame(requestExtensions, resolved.extensions)
    }

    /**
     * Replaces a lower extension object instead of merging its members.
     */
    @Test
    fun replacesALowerExtensionObjectAsAWhole() {
        val overrideExtensions = JsonValue.ObjectValue.of(listOf("source" to JsonValue.StringValue("override")))
        val requestExtensions =
            JsonValue.ObjectValue.of(
                listOf(
                    "source" to JsonValue.StringValue("request"),
                    "extra" to JsonValue.StringValue("kept-only-when-selected"),
                ),
            )
        val resolved =
            success(
                DefaultServiceAccessResolver().resolve(
                    serviceAccessOverride =
                        ServiceAccess(
                            endpoint = UriValue.absolute("https://override.example/v1"),
                            authorization = NamedAuthorization(OpenIdentifier.of("authorization.override")),
                            extensions = overrideExtensions,
                        ),
                    requestServiceAccess = ServiceAccess(extensions = requestExtensions),
                    defaultServiceAccess = null,
                    integrationServiceAccess = null,
                ),
            )

        // The higher object wins as a whole. The request member is not copied in beside it.
        assertSame(overrideExtensions, resolved.extensions)
        assertEquals(null, resolved.extensions["extra"])
    }

    /**
     * Treats an empty string as a supplied scalar.
     */
    @Test
    fun keepsAnEmptyStringFromAHigherLayer() {
        val resolved =
            success(
                DefaultServiceAccessResolver().resolve(
                    serviceAccessOverride =
                        ServiceAccess(
                            endpoint = UriValue.absolute("https://override.example/v1"),
                            authorization = NamedAuthorization(OpenIdentifier.of("authorization.override")),
                            apiVersion = "",
                        ),
                    requestServiceAccess = ServiceAccess(apiVersion = "request"),
                    defaultServiceAccess = null,
                    integrationServiceAccess = null,
                ),
            )

        // An empty string is present. It is not the same as omitting the field.
        assertEquals("", resolved.apiVersion)
    }

    /**
     * Fills every field from the integration layer when the three layers above omit them.
     */
    @Test
    fun usesTheIntegrationLayerWhenUpperLayersAreOmitted() {
        val integration =
            ServiceAccess(
                endpoint = UriValue.absolute("https://integration.example/v1"),
                authorization = NamedAuthorization(OpenIdentifier.of("authorization.integration")),
                headers = listOf(HeaderField.of("x-integration", "1")),
                query = listOf(QueryField.of("region", "east")),
                apiVersion = "integration",
                projectId = "integration-project",
                tenantId = "integration-tenant",
                extensions = JsonValue.ObjectValue.of(listOf("source" to JsonValue.StringValue("integration"))),
            )
        val resolved =
            success(
                DefaultServiceAccessResolver().resolve(
                    serviceAccessOverride = null,
                    requestServiceAccess = null,
                    defaultServiceAccess = null,
                    integrationServiceAccess = integration,
                ),
            )

        // The lowest layer is a real layer. It is used only for fields the higher layers omitted.
        assertEquals(integration, resolved)
        assertNotSame(integration, resolved)
    }

    /**
     * Reports a missing endpoint or authorization without copying caller values.
     */
    @Test
    fun reportsIncompleteAccessWithoutCallerValues() {
        val endpoint = "https://client.example/secret-path"
        val secretHeader = "secret-header-value"
        val failure =
            assertIs<ProcessingResult.Failure>(
                DefaultServiceAccessResolver().resolve(
                    serviceAccessOverride = null,
                    requestServiceAccess = null,
                    defaultServiceAccess =
                        ServiceAccess(
                            endpoint = UriValue.absolute(endpoint),
                            headers = listOf(HeaderField.of("x-secret", secretHeader)),
                        ),
                    integrationServiceAccess = null,
                ),
            )

        // The flags say which required field is absent. The endpoint and header stay out of the text.
        assertEquals(ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE, failure.error.code)
        assertEquals(ErrorCategory.invalidRequest, failure.error.category)
        assertEquals(InteractionPhase.resolution, failure.error.phase)
        assertEquals(
            "Service access resolution requires an absolute endpoint and an authorization.",
            failure.error.message,
        )
        val diagnostic = failure.diagnostics.single()
        assertEquals(ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE, diagnostic.code)
        assertEquals(Diagnostic.Severity.Error, diagnostic.severity)
        assertEquals("Resolved service access is missing a required field.", diagnostic.message)
        val details = assertIs<JsonValue.ObjectValue>(diagnostic.details)
        assertEquals(JsonValue.BooleanValue(false), details["missingEndpoint"])
        assertEquals(JsonValue.BooleanValue(true), details["missingAuthorization"])
        val observed = "${failure.error.message}\n$diagnostic"
        assertFalse(observed.contains(endpoint))
        assertFalse(observed.contains(secretHeader))
    }

    /**
     * Names a missing endpoint separately from a missing authorization.
     */
    @Test
    fun namesAMissingEndpoint() {
        val failure =
            assertIs<ProcessingResult.Failure>(
                DefaultServiceAccessResolver().resolve(
                    serviceAccessOverride = null,
                    requestServiceAccess = null,
                    defaultServiceAccess = null,
                    integrationServiceAccess =
                        ServiceAccess(authorization = NamedAuthorization(OpenIdentifier.of("authorization.integration"))),
                ),
            )
        val details = assertIs<JsonValue.ObjectValue>(failure.diagnostics.single().details)

        // Both flags are independent. Authorization alone does not invent an endpoint.
        assertEquals(JsonValue.BooleanValue(true), details["missingEndpoint"])
        assertEquals(JsonValue.BooleanValue(false), details["missingAuthorization"])
    }

    /**
     * Stores the default merge beside the request and leaves both request instances unchanged.
     */
    @Test
    fun storesTheDefaultMergeWithoutRewritingTheRequest() {
        val requestAccess =
            ServiceAccess(
                endpoint = UriValue.absolute("https://request.example/v1"),
                authorization = NamedAuthorization(OpenIdentifier.of("authorization.request")),
                headers = listOf(HeaderField.of("x-request", "1")),
            )
        val request = textRequest(requestAccess)
        val prepared =
            runBlocking {
                prepareInteraction(
                    request,
                    InteractionOptions(
                        serviceAccessOverride = ServiceAccess(projectId = "override-project"),
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.request"))),
                            ),
                    ),
                    InteractionMode.unary,
                    ModelClientConfiguration(defaultServiceAccess = ServiceAccess(apiVersion = "client")),
                    ServiceAccess(tenantId = "integration-tenant"),
                    componentSources = suppliedComponents(),
                )
            }

        // The caller's request keeps its layer. The prepared copy carries the merged access.
        assertSame(request, prepared.sourceRequest)
        assertSame(requestAccess, request.serviceAccess)
        assertSame(prepared.resolvedServiceAccess, prepared.request.serviceAccess)
        assertNotSame(requestAccess, prepared.resolvedServiceAccess)
        assertEquals(requestAccess.endpoint, prepared.resolvedServiceAccess.endpoint)
        assertSame(requestAccess.authorization, prepared.resolvedServiceAccess.authorization)
        assertEquals(requestAccess.headers, prepared.resolvedServiceAccess.headers)
        assertEquals("client", prepared.resolvedServiceAccess.apiVersion)
        assertEquals("override-project", prepared.resolvedServiceAccess.projectId)
        assertEquals("integration-tenant", prepared.resolvedServiceAccess.tenantId)
        assertIs<DefaultServiceAccessResolver>(prepared.serviceAccessResolver)
    }

    /**
     * Uses the call resolver and does not also run the client resolver or the default merger.
     */
    @Test
    fun replacesTheDefaultWithTheInjectedResolver() {
        val produced =
            ServiceAccess(
                endpoint = UriValue.absolute("https://injected.example/v1"),
                authorization = NamedAuthorization(OpenIdentifier.of("authorization.injected")),
            )
        val overrideAccess = ServiceAccess(endpoint = UriValue.absolute("https://override.example/v1"))
        val clientAccess = ServiceAccess(endpoint = UriValue.absolute("https://client.example/v1"))
        val integrationAccess = ServiceAccess(endpoint = UriValue.absolute("https://integration.example/v1"))
        val callResolver = RecordingAccessResolver(ProcessingResult.Success(produced))
        val clientResolver = RecordingAccessResolver(ProcessingResult.Success(clientAccess))
        val request = textRequest(null)
        val prepared =
            runBlocking {
                prepareInteraction(
                    request,
                    InteractionOptions(
                        serviceAccessOverride = overrideAccess,
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                serviceAccessResolver = callResolver,
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.injected"))),
                            ),
                    ),
                    InteractionMode.unary,
                    ModelClientConfiguration(
                        defaultServiceAccess = clientAccess,
                        components = RuntimeComponents(serviceAccessResolver = clientResolver),
                    ),
                    integrationAccess,
                    componentSources = suppliedComponents(),
                )
            }

        // The call resolver sees all four layers. The client resolver is not a second merge.
        assertSame(produced, prepared.resolvedServiceAccess)
        assertSame(callResolver, prepared.serviceAccessResolver)
        assertEquals(1, callResolver.calls)
        assertSame(overrideAccess, callResolver.overrideAccess)
        assertNullAccess(callResolver.requestAccess)
        assertSame(clientAccess, callResolver.clientAccess)
        assertSame(integrationAccess, callResolver.integrationAccess)
        assertEquals(0, clientResolver.calls)
        assertSame(null, request.serviceAccess)
    }

    /**
     * Uses the client resolver when the call does not supply one.
     */
    @Test
    fun usesTheClientResolverWhenTheCallOmitsOne() {
        val produced =
            ServiceAccess(
                endpoint = UriValue.absolute("https://client.example/v1"),
                authorization = NamedAuthorization(OpenIdentifier.of("authorization.client")),
            )
        val clientResolver = RecordingAccessResolver(ProcessingResult.Success(produced))
        val prepared =
            runBlocking {
                prepareInteraction(
                    textRequest(null),
                    InteractionOptions(
                        components =
                            RuntimeComponents(
                                taskProtocolAdapter = supportingAdapter(),
                                authorizationHandlers =
                                    listOf(FakeAuthorizationHandler(OpenIdentifier.of("authorization.client"))),
                            ),
                    ),
                    InteractionMode.unary,
                    ModelClientConfiguration(components = RuntimeComponents(serviceAccessResolver = clientResolver)),
                    componentSources = suppliedComponents(),
                )
            }

        // No call resolver means the client resolver is the only one. The default merger does not run after it.
        assertSame(clientResolver, prepared.serviceAccessResolver)
        assertSame(produced, prepared.resolvedServiceAccess)
        assertEquals(1, clientResolver.calls)
    }

    /**
     * Does not resolve access when adapter selection has already failed.
     */
    @Test
    fun doesNotResolveAccessBeforeAnAdapterIsSelected() {
        val resolver =
            RecordingAccessResolver(
                ProcessingResult.Success(
                    ServiceAccess(
                        endpoint = UriValue.absolute("https://client.example/v1"),
                        authorization = NamedAuthorization(OpenIdentifier.of("authorization.client")),
                    ),
                ),
            )
        val thrown =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        textRequest(null),
                        InteractionOptions(),
                        InteractionMode.unary,
                        ModelClientConfiguration(components = RuntimeComponents(serviceAccessResolver = resolver)),
                    )
                }
            }

        // Missing integration stops at adapter selection. Access resolution has not started.
        assertEquals(ModelInteractionErrorCodes.MISSING_MODEL_INTEGRATION, thrown.error.code)
        assertEquals(0, resolver.calls)
    }

    /**
     * Returns the success value.
     */
    private fun success(result: ProcessingResult<ServiceAccess>): ServiceAccess {
        // A failure here means the fixture itself was incomplete, which these cases do not expect.
        return assertIs<ProcessingResult.Success<ServiceAccess>>(result).value
    }

    /**
     * Returns a text request with [access] as its own layer.
     */
    private fun textRequest(access: ServiceAccess?): ModelRequest {
        // The protocol is outside the chat family. Access resolution does not look at it.
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        val task =
            ConversationTask(
                descriptor = TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                messages = listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
            )
        return ModelRequest(target, task, access)
    }

    /**
     * Returns an adapter that accepts this call so access resolution can run.
     */
    private fun supportingAdapter(): FakeTaskProtocolAdapter {
        // The scripted plan is unused. The adapter only has to pass supports.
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
     * Asserts that the recorded request layer was omitted.
     */
    private fun assertNullAccess(access: ServiceAccess?) {
        // A null request layer must stay null. It is not replaced by another layer before the resolver sees it.
        assertSame(null, access)
    }
}

/**
 * Authorization description distinguished by [kind].
 */
private class NamedAuthorization(
    override val kind: OpenIdentifier,
) : Authorization

/**
 * Access resolver that records the four layers and returns a fixed result.
 */
private class RecordingAccessResolver(
    private val result: ProcessingResult<ServiceAccess>,
) : ServiceAccessResolver {
    /** Times [resolve] was called. */
    var calls: Int = 0

    /** Override layer received by the last call. */
    var overrideAccess: ServiceAccess? = null

    /** Request layer received by the last call. */
    var requestAccess: ServiceAccess? = null

    /** Client layer received by the last call. */
    var clientAccess: ServiceAccess? = null

    /** Integration layer received by the last call. */
    var integrationAccess: ServiceAccess? = null

    /**
     * Identity of this recording resolver.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "service-access.recording",
            version = "0.1.0",
            capabilities = emptySet(),
            source = ComponentDescriptor.APPLICATION,
        )

    /**
     * Records the four layers and returns the configured result.
     */
    override fun resolve(
        serviceAccessOverride: ServiceAccess?,
        requestServiceAccess: ServiceAccess?,
        defaultServiceAccess: ServiceAccess?,
        integrationServiceAccess: ServiceAccess?,
    ): ProcessingResult<ServiceAccess> {
        // The result is not merged with the layers. The runtime must not merge it again.
        calls += 1
        overrideAccess = serviceAccessOverride
        requestAccess = requestServiceAccess
        clientAccess = defaultServiceAccess
        integrationAccess = integrationServiceAccess
        return result
    }
}
