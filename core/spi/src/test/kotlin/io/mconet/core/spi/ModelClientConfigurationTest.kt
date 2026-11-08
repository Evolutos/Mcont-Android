// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.DEFAULT_MAX_IMAGE_BYTES
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.UriValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Checks client defaults, the image reader, and the image byte ceiling.
 */
class ModelClientConfigurationTest {
    /**
     * Starts with no target, no access, no reader, and the domain image ceiling.
     */
    @Test
    fun startsFromTheDomainImageCeiling() {
        val configuration = ModelClientConfiguration()

        // Omitted values stay null. The ceiling is the shared 20 MiB constant.
        assertNull(configuration.defaultTarget)
        assertNull(configuration.defaultServiceAccess)
        assertNull(configuration.components.transport)
        assertNull(configuration.components.authorizationHandlers)
        assertNull(configuration.imageSourceReader)
        assertEquals(DEFAULT_MAX_IMAGE_BYTES, configuration.maxImageBytes)
    }

    /**
     * Stores the supplied target, access, reader, and ceiling.
     */
    @Test
    fun storesTheSuppliedClientDefaults() {
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.chat"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "gpt-4",
            )
        val access = ServiceAccess(endpoint = UriValue.absolute("https://api.example/v1"))
        val reader =
            ImageSourceReader { uri, _ ->
                // The configuration test does not read an image. The reader is only stored.
                ImageSourceResponse(ImmutableBytes.EMPTY, null, uri)
            }
        val configuration =
            ModelClientConfiguration(
                defaultTarget = target,
                defaultServiceAccess = access,
                imageSourceReader = reader,
                maxImageBytes = 9007199254740991L,
            )

        // The reader is the supplied instance. The ceiling is the largest safe integer.
        assertSame(target, configuration.defaultTarget)
        assertSame(access, configuration.defaultServiceAccess)
        assertSame(reader, configuration.imageSourceReader)
        assertEquals(9007199254740991L, configuration.maxImageBytes)
    }

    /**
     * Rejects a ceiling that is zero, negative, or past the safe-integer span.
     */
    @Test
    fun rejectsAnImageCeilingOutsideTheSafeIntegerSpan() {
        val rejected = listOf(0L, -1L, 9007199254740992L)
        for (ceiling in rejected) {
            // Each illegal ceiling fails before a client could use it. The number is not echoed.
            val failure =
                assertFailsWith<IllegalArgumentException> {
                    ModelClientConfiguration(maxImageBytes = ceiling)
                }
            assertEquals("The image byte limit must be a positive safe integer.", failure.message)
        }
    }
}
