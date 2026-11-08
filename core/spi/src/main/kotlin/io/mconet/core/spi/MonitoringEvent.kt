// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.InteractionPhase

/**
 * One observation emitted while an interaction runs.
 *
 * [name] identifies the observation. [phase] is the stage that emitted it.
 * [message] is the text shown with the observation. The event has no
 * credential, authorization description, cookie, or body.
 */
data class MonitoringEvent(
    /** Observation name, stored as supplied. */
    val name: String,
    /** Stage that emitted the observation. */
    val phase: InteractionPhase,
    /** Observation text, stored as supplied. */
    val message: String,
)
