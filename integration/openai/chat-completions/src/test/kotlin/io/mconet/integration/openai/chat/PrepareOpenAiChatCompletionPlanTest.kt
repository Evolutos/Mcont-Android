// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.SecretValue
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.CredentialSource
import io.mconet.core.spi.ProtocolExecutionPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame

class PrepareOpenAiChatCompletionPlanTest {
    @Test
    fun plansJsonWithoutReadingACredential() {
        var reads = 0
        val source =
            CredentialSource {
                reads += 1
                SecretValue.of("plan-secret")
            }
        val authorization = SourcedAuthorization(source)
        val access =
            ServiceAccess(
                endpoint = UriValue.absolute("https://example.test/v1"),
                authorization = authorization,
            )
        val strict = prepare(access, CompatibilityPolicy.strict)
        val compatible = prepare(access, CompatibilityPolicy.compatible)
        val success = assertIs<ProcessingResult.Success<ProtocolExecutionPlan>>(strict)
        assertEquals("POST", success.value.method)
        assertEquals("/chat/completions", success.value.path)
        assertEquals("application/json", success.value.primaryMediaType)
        assertEquals("json", success.value.structuredSuffix)
        assertEquals("none", success.value.bodySigningMode)
        assertEquals("protocol.openai.chat-request", success.value.requestTypeId.value)
        assertEquals("protocol.openai.chat-response", success.value.successTypeId.value)
        assertEquals("protocol.openai.chat-error", success.value.errorTypeId.value)
        assertEquals(strict, compatible)
        assertSame(source, authorization.source)
        assertEquals(0, reads)
        assertFalse(success.toString().contains("plan-secret"))
    }

    @Test
    fun rejectsIncompleteAccess() {
        val missingEndpoint = prepare(ServiceAccess(authorization = PlanAuthorization))
        val missingAuthorization =
            prepare(ServiceAccess(endpoint = UriValue.absolute("https://example.test/v1")))
        val absent = prepare(null)
        assertEquals(
            ModelInteractionErrorCodes.MISSING_SERVICE_ENDPOINT,
            assertIs<ProcessingResult.Failure>(missingEndpoint).error.code,
        )
        assertEquals(
            ModelInteractionErrorCodes.MISSING_AUTHORIZATION,
            assertIs<ProcessingResult.Failure>(missingAuthorization).error.code,
        )
        assertEquals(
            ModelInteractionErrorCodes.MISSING_SERVICE_ENDPOINT,
            assertIs<ProcessingResult.Failure>(absent).error.code,
        )
    }
}

private object PlanAuthorization : Authorization {
    override val kind: OpenIdentifier = OpenIdentifier.of("authorization.none")
}

private class SourcedAuthorization(
    val source: CredentialSource,
) : Authorization {
    override val kind: OpenIdentifier = OpenIdentifier.of("authorization.bearer")
}

private fun prepare(
    access: ServiceAccess?,
    policy: CompatibilityPolicy = CompatibilityPolicy.strict,
): ProcessingResult<ProtocolExecutionPlan> =
    prepareOpenAiChatCompletionPlan(
        request =
            ModelRequest(
                target =
                    ModelTarget(
                        serviceId = OpenIdentifier.of("service.example"),
                        protocolId = OpenIdentifier.of("openai.chat.completions"),
                        modelName = "gpt-test",
                    ),
                task =
                    ConversationTask(
                        descriptor = TaskDescriptor(type = OpenIdentifier.of("conversation.generate")),
                    ),
                serviceAccess = access,
            ),
        mode = InteractionMode.unary,
        policy = policy,
    )
