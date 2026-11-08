// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput
import io.mconet.core.spi.Monitor
import io.mconet.core.spi.MonitoringEvent
import kotlinx.coroutines.CancellationException

/**
 * Publishes one terminal observation.
 *
 * A null [monitor] does nothing. A [CancellationException] from the monitor is
 * rethrown. Any other monitor failure is ignored so it cannot replace the
 * interaction result. The event text is the only payload.
 */
internal suspend fun publishTerminal(
    monitor: Monitor?,
    event: MonitoringEvent,
) {
    // No observer means there is no terminal record to store.
    if (monitor == null) {
        return
    }
    try {
        monitor.onEvent(event)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // The interaction result is already decided. The monitor text is not stored again.
    }
}

/**
 * Returns the observation for one assembled output.
 *
 * The message carries the status only. Response text is not copied.
 */
internal fun completedEvent(output: ModelOutput): MonitoringEvent {
    // The status is the public outcome. The response text stays out of the observation.
    return MonitoringEvent(
        name = INTERACTION_COMPLETED,
        phase = InteractionPhase.responseParsing,
        message = "status=${output.status.value}",
    )
}

/**
 * Returns the observation for one failure after send was attempted.
 *
 * The message does not copy [failed]'s text, because that text can contain a
 * response or a secret. A classified failure contributes its code only.
 */
internal fun failedEvent(failed: Exception): MonitoringEvent {
    // The code is stable. The exception message is not a safe observation.
    val classified = failed as? ModelInteractionException
    val code = classified?.error?.code ?: "unclassified"
    return MonitoringEvent(
        name = INTERACTION_FAILED,
        phase = classified?.error?.phase ?: InteractionPhase.decoding,
        message = "code=$code",
    )
}

/** Observation emitted after one interaction assembles an output. */
internal const val INTERACTION_COMPLETED: String = "interaction.completed"

/** Observation emitted after send when the interaction does not assemble an output. */
internal const val INTERACTION_FAILED: String = "interaction.failed"
