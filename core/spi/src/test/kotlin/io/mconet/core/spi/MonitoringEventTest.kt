// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.InteractionPhase
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that an observation stores its name, phase, and message.
 */
class MonitoringEventTest {
    /**
     * Keeps the supplied text and the phase without adding another field.
     */
    @Test
    fun storesTheNamePhaseAndMessage() {
        val event =
            MonitoringEvent(
                name = " request.prepared ",
                phase = InteractionPhase.planning,
                message = " plan ready ",
            )

        // Spaces stay in the name and message. The phase is the planning stage.
        assertEquals(" request.prepared ", event.name)
        assertEquals(InteractionPhase.planning, event.phase)
        assertEquals(" plan ready ", event.message)
    }
}
