// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Default maximum number of bytes for one image artifact.
 *
 * The ceiling is 20 MiB. It limits a single image and is independent of the
 * unary response body, the streaming error body, and the streaming frame
 * ceilings. A caller can supply a different maximum for one client.
 */
const val DEFAULT_MAX_IMAGE_BYTES: Long = 20L * 1024L * 1024L
