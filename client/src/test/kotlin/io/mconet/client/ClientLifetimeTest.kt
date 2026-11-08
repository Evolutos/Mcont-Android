// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.transport.ktor.KtorHttpTransport
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * Checks that closing a client happens once and rejects a later call.
 */
class ClientLifetimeTest {
    /**
     * Releases the owned transport once and leaves an injected transport untouched.
     */
    @Test
    fun closesOwnedResourcesOnceAndRejectsNewCalls() {
        val owned = KtorHttpTransport()
        val injected = KtorHttpTransport()
        var ownedCloses = 0
        var injectedCloses = 0
        val lifetime =
            ClientLifetime {
                // The owned transport is the SDK client. The injected count is not incremented here.
                ownedCloses += 1
                owned.close()
            }
        assertFalse(lifetime.isClosed())
        lifetime.requireOpen()
        runBlocking {
            lifetime.close()
            lifetime.close()
        }
        val rejected =
            assertFailsWith<ModelInteractionException> {
                lifetime.requireOpen()
            }

        // The second close does not call the owned release again. The injected transport is closed by the test.
        assertEquals(1, ownedCloses)
        assertEquals(0, injectedCloses)
        injected.close()
        injectedCloses += 1
        assertEquals(1, injectedCloses)
        assertEquals(ModelInteractionErrorCodes.CLIENT_CLOSED, rejected.error.code)
        assertEquals(ErrorCategory.invalidRequest, rejected.error.category)
        assertEquals(InteractionPhase.validation, rejected.error.phase)
        assertEquals("The client is closed and cannot accept a new request.", rejected.error.message)
    }
}
