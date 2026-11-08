// Copyright © 2026 Mcont.

package io.mconet.testing

import io.mconet.core.spi.Monitor
import io.mconet.core.spi.MonitoringEvent

/**
 * Monitor that keeps the observations it receives.
 *
 * [onEvent] appends the event. The record stores that event and does not add
 * a credential, an authorization description, a cookie, or a body. The monitor
 * does not change the event.
 */
class RecordingMonitor : Monitor {
    private val records = mutableListOf<MonitoringEvent>()

    /**
     * Returns the observations in order.
     *
     * The list is a copy of the record.
     */
    fun events(): List<MonitoringEvent> {
        // The copy contains the events as they were received.
        return records.toList()
    }

    /**
     * Records [event].
     */
    override suspend fun onEvent(event: MonitoringEvent) {
        // The event is stored unchanged. No credential field is added.
        records += event
    }
}
