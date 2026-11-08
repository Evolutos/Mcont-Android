// Copyright © 2026 Mcont.

package io.mconet.core.spi

/**
 * Reads observations emitted by one interaction.
 *
 * [onEvent] receives the observation. The monitor does not change the event,
 * the request, or the response, and it is not a component slot.
 */
fun interface Monitor {
    /**
     * Receives [event] after it has been emitted.
     */
    suspend fun onEvent(event: MonitoringEvent)
}
