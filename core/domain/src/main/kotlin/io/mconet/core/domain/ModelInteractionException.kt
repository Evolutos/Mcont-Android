// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Thrown form of a [ModelInteractionError].
 *
 * The exception message and cause are the record's message and cause. [error]
 * remains available so a catch site can read the code, category, and phase
 * without parsing the message. The record is not copied into a second failure.
 */
class ModelInteractionException(
    val error: ModelInteractionError,
) : Exception(error.message, error.cause)
