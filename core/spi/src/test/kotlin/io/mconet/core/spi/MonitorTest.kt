// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.InteractionPhase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that a monitor receives an observation and does not rewrite it.
 */
class MonitorTest {
    /**
     * Records the event that was passed to the monitor.
     */
    @Test
    fun recordsTheEventItReceives() {
        val seen = mutableListOf<MonitoringEvent>()
        val monitor =
            Monitor { event ->
                // The event is stored as received. The monitor does not change its fields.
                seen += event
            }
        val event = MonitoringEvent("request.prepared", InteractionPhase.planning, "plan ready")
        runBlocking { monitor.onEvent(event) }

        // The recorded observation is the same name, phase, and message.
        assertEquals(listOf(event), seen)
    }
}
