// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Task family selected for one interaction.
 *
 * [type] identifies the family, such as a conversation task. The descriptor
 * does not include a mode, a model target, or the task payload.
 */
data class TaskDescriptor(
    /** Task-family identifier. */
    val type: OpenIdentifier,
)
