// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ModelOutput
import io.mconet.core.spi.InteractionOptions

/**
 * Returns the assembled output of one text conversation.
 *
 * The request is exactly [conversationRequest] for [input]. [options] is passed
 * to [ModelClient.interact] and is not given a different mode or component set
 * here. This function does not stream, append messages, or call a tool.
 */
suspend fun interactWithText(
    client: ModelClient,
    input: ConversationRequestInput,
    options: InteractionOptions = InteractionOptions(),
): ModelOutput {
    // One constructor keeps the wire body identical to conversationRequest.
    return client.interact(conversationRequest(input), options)
}
