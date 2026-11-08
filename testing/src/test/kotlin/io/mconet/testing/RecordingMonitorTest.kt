// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.domain.InteractionPhase
import io.mconet.core.spi.MonitoringEvent
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that a monitor records an observation and nothing else.
 */
class RecordingMonitorTest {
    /**
     * Keeps the name, phase, and message of one event.
     */
    @Test
    fun recordsTheEvent() {
        val monitor = RecordingMonitor()
        val event = MonitoringEvent(" request.prepared ", InteractionPhase.planning, " plan ready ")
        runBlocking { monitor.onEvent(event) }

        // The recorded event is the supplied observation. Its text is not a credential.
        assertEquals(listOf(event), monitor.events())
        assertEquals(" request.prepared ", monitor.events().single().name)
        assertEquals(InteractionPhase.planning, monitor.events().single().phase)
        assertEquals(" plan ready ", monitor.events().single().message)
    }
}
