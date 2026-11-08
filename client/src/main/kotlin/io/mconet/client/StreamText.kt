// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.spi.InteractionOptions

/**
 * Returns a text stream for one conversation.
 *
 * The request is exactly [conversationRequest] for [input]. [options] is passed
 * to [ModelClient.stream] and is not given a different mode or component set
 * here. The returned [TextStreamInteraction] is the object from that call and
 * has not been collected. This function does not make a unary call or call a tool.
 */
fun streamText(
    client: ModelClient,
    input: ConversationRequestInput,
    options: InteractionOptions = InteractionOptions(),
): TextStreamInteraction {
    // One constructor keeps the wire body identical to conversationRequest.
    return client.stream(conversationRequest(input), options)
}
