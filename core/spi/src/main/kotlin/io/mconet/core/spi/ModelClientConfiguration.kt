// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.DEFAULT_MAX_IMAGE_BYTES
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.ServiceAccess

/**
 * Configuration used to build one model client.
 *
 * [defaultTarget] and [defaultServiceAccess] are absent when null.
 * [components] supplies the slots for this client; a null slot inside it means
 * that slot was omitted. [imageSourceReader] is the one remote-image reader
 * for the client and is absent when null. [maxImageBytes] is the positive
 * safe-integer ceiling for one image. This configuration does not install a
 * transport or a reader of its own.
 */
data class ModelClientConfiguration(
    /** Target used as the client default, when the caller supplied one. */
    val defaultTarget: ModelTarget? = null,
    /** Access used as the client default, when the caller supplied one. */
    val defaultServiceAccess: ServiceAccess? = null,
    /** Component slots for this client. */
    val components: RuntimeComponents = RuntimeComponents(),
    /** Remote-image reader for this client, when the caller supplied one. */
    val imageSourceReader: ImageSourceReader? = null,
    /** Maximum number of bytes read for one image. */
    val maxImageBytes: Long = DEFAULT_MAX_IMAGE_BYTES,
) {
    init {
        // The default ceiling is already inside the span. Every stored ceiling uses the same rule.
        require(isPositiveSafeInteger(maxImageBytes)) {
            "The image byte limit must be a positive safe integer."
        }
    }
}

/**
 * Largest magnitude that remains a JSON safe integer.
 */
private const val MAX_SAFE_INTEGER: Long = 9007199254740991L

/**
 * Returns whether [value] is a positive safe integer.
 */
private fun isPositiveSafeInteger(value: Long): Boolean {
    // Zero and a count past the safe-integer span are not an image ceiling.
    return value > 0L && value <= MAX_SAFE_INTEGER
}
