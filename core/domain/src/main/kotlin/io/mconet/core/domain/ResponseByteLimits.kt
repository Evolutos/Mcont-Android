// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Byte ceilings applied to a model response.
 *
 * Each ceiling is a positive integer that JavaScript can represent exactly.
 * A caller can replace any ceiling on one interaction. These values count
 * bytes. They do not express a connection timeout, a request timeout, or a
 * socket timeout.
 */
object ResponseByteLimits {
    /**
     * Maximum number of bytes accepted for one complete unary response body.
     *
     * The ceiling is 16 MiB.
     */
    const val MAX_RESPONSE_BODY_BYTES: Long = 16L * 1024L * 1024L

    /**
     * Maximum number of bytes collected from an initial streaming error body.
     *
     * The ceiling is 1 MiB.
     */
    const val MAX_STREAMING_ERROR_BODY_BYTES: Long = 1024L * 1024L

    /**
     * Maximum number of encoded bytes accepted for one streaming frame.
     *
     * The ceiling is 2 MiB.
     */
    const val MAX_FRAME_BYTES: Long = 2L * 1024L * 1024L
}
