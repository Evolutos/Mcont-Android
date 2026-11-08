// Copyright © 2026 Mcont.

package io.mconet.client

/**
 * One text fragment from a server-stream response.
 *
 * [text] is the fragment as produced. It is not trimmed, and the empty string
 * is still a fragment. This type does not start a read, buffer later fragments,
 * or assemble a [io.mconet.core.domain.ModelOutput].
 */
data class TextStreamEvent(
    /** Fragment text, stored as supplied. */
    val text: String,
)
