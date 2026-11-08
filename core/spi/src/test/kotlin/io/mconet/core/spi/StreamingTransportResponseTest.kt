// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.TransportOutcome
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that streaming metadata stays separate from the frame flow.
 */
class StreamingTransportResponseTest {
    /**
     * Exposes the status before the frames are collected.
     */
    @Test
    fun keepsMetadataApartFromTheFrames() {
        val frames = flowOf(ImmutableBytes.copyOf(byteArrayOf(1)), ImmutableBytes.copyOf(byteArrayOf(2)))
        val response = StreamingTransportResponse(TransportResponseMetadata(TransportOutcome.success, 200), frames)
        val collected = runBlocking { response.body.toList() }

        // The status is readable without joining the frames, and both frames stay in order.
        assertEquals(200, response.metadata.statusCode)
        assertEquals(
            listOf(listOf<Byte>(1), listOf<Byte>(2)),
            collected.map { frame -> frame.toByteArray().toList() },
        )
    }
}
