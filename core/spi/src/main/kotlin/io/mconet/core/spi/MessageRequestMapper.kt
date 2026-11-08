// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.TextMessage

/**
 * Replaces the message list inside one protocol request.
 *
 * [mapMessages] receives the messages and returns an erased value that has not
 * been encoded. The result replaces only that message list. This interface does
 * not choose a protocol or send a request.
 */
fun interface MessageRequestMapper {
    /**
     * Returns the unencoded message payload for [messages].
     */
    fun mapMessages(messages: List<TextMessage>): ErasedRuntimeValue
}
