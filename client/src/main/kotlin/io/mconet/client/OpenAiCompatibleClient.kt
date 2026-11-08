// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.authorization.standard.ApiKeyHeaderAuthorizationHandler
import io.mconet.authorization.standard.BearerAuthorizationHandler
import io.mconet.authorization.standard.NoAuthorizationHandler
import io.mconet.codec.json.JsonErrorPayloadDecoder
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.RuntimeComponents
import io.mconet.integration.openai.chat.OpenAiChatCompletionAdapter
import io.mconet.integration.openai.chat.OpenAiChatServerStreamReader
import io.mconet.transport.ktor.KtorHttpTransport
import io.mconet.transport.ktor.KtorImageSourceReader

/**
 * Returns a chat client whose defaults are [target] and [serviceAccess].
 *
 * Those two arguments are the only source of the client target and service
 * access. A non-null [ModelClientConfiguration.defaultTarget] or
 * [ModelClientConfiguration.defaultServiceAccess] fails before a client or an
 * HTTP engine is created, and the two values are not merged. The client
 * installs the chat adapter, the port-wrapped JSON encoder and success
 * decoder, the generic JSON error decoder, a Ktor transport that also opens,
 * the chat server-stream reader, the no-auth, API-key, and bearer handlers,
 * and a resolver for the one chat binding. An image reader in [configuration]
 * is used; otherwise the reader shares the transport engine. [close] closes
 * that transport and rejects later calls. An injected image reader is not closed.
 * The protocol is not derived from the model name or the endpoint.
 * A null component slot keeps the chat default. A non-null slot replaces
 * that slot, and an empty handler list removes the three chat handlers.
 */
fun openAiCompatibleClient(
    target: ModelTarget,
    serviceAccess: ServiceAccess,
    configuration: ModelClientConfiguration = ModelClientConfiguration(),
): ModelClient {
    // A conflicting default is an argument error. No engine is created for it.
    require(configuration.defaultTarget == null) {
        "The factory argument already sets the client target."
    }
    require(configuration.defaultServiceAccess == null) {
        "The factory argument already sets the client service access."
    }
    val transport = KtorHttpTransport()
    val imageReader = configuration.imageSourceReader ?: KtorImageSourceReader(transport)
    val adapter = OpenAiChatCompletionAdapter()
    val installed =
        ModelClientConfiguration(
            defaultTarget = target,
            defaultServiceAccess = serviceAccess,
            components = chatComponents(transport, adapter).overriddenBy(configuration.components),
            imageSourceReader = imageReader,
            maxImageBytes = configuration.maxImageBytes,
        )
    // The transport created here is the owned client. The image reader uses its engine.
    return ConfiguredModelClient(installed, ClientLifetime { transport.close() })
}

/**
 * Returns the chat components installed before a caller replaces a slot.
 *
 * The resolver contains the one chat binding. The error decoder stays the
 * generic JSON decoder. [transport] is both the send and open implementation.
 */
private fun chatComponents(
    transport: KtorHttpTransport,
    adapter: OpenAiChatCompletionAdapter,
): RuntimeComponents {
    // The binding key is the protocol and the conversation task. The model name is absent.
    val resolver =
        chatIntegrationResolver(
            listOf(
                ChatBinding(
                    protocol = OpenIdentifier.of(CHAT_PROTOCOL),
                    task = OpenIdentifier.of(CHAT_TASK),
                    adapter = adapter,
                ),
            ),
        )
    return RuntimeComponents(
        modelIntegrationResolver = resolver,
        taskProtocolAdapter = adapter,
        payloadEncoder = OpenAiChatJsonEncoder(),
        successPayloadDecoder = OpenAiChatJsonSuccessDecoder(),
        errorPayloadDecoder = JsonErrorPayloadDecoder(),
        transport = transport,
        serverStreamReader = OpenAiChatServerStreamReader(),
        authorizationHandlers =
            listOf(
                NoAuthorizationHandler(),
                ApiKeyHeaderAuthorizationHandler(),
                BearerAuthorizationHandler(),
            ),
    )
}

/**
 * Returns the chat components with each non-null slot from [caller] replacing it.
 *
 * A null slot keeps the chat component. An empty [RuntimeComponents.authorizationHandlers]
 * list is present, so it removes the chat handlers instead of keeping them.
 */
private fun RuntimeComponents.overriddenBy(caller: RuntimeComponents): RuntimeComponents {
    // Each slot is replaced as a whole. A lower slot is not merged field by field.
    return RuntimeComponents(
        modelIntegrationResolver = caller.modelIntegrationResolver ?: modelIntegrationResolver,
        taskProtocolAdapter = caller.taskProtocolAdapter ?: taskProtocolAdapter,
        serviceAccessResolver = caller.serviceAccessResolver ?: serviceAccessResolver,
        payloadEncoder = caller.payloadEncoder ?: payloadEncoder,
        successPayloadDecoder = caller.successPayloadDecoder ?: successPayloadDecoder,
        errorPayloadDecoder = caller.errorPayloadDecoder ?: errorPayloadDecoder,
        transport = caller.transport ?: transport,
        serverStreamReader = caller.serverStreamReader ?: serverStreamReader,
        authorizationHandlerResolver = caller.authorizationHandlerResolver ?: authorizationHandlerResolver,
        authorizationHandlers = caller.authorizationHandlers ?: authorizationHandlers,
    )
}

/** Protocol id of the one chat binding. */
private const val CHAT_PROTOCOL: String = "openai.chat.completions"

/** Task type of the one chat binding. */
private const val CHAT_TASK: String = "conversation.generate"
