// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Maps a reported finish reason to an output status.
 *
 * The returned status is a separate fact. This function does not change
 * [finishReason]. `stop` is completed, `length` is incomplete, `content_filter`
 * is filtered, and both `tool_calls` and `function_call` require action. Any
 * other legal reason maps to [OutputStatus.unknown]. Comparison is
 * case-sensitive.
 */
fun outputStatusForFinishReason(finishReason: OpenIdentifier): OutputStatus {
    // The reason text stays with the caller. Only the status vocabulary is selected here.
    return when (finishReason.value) {
        "stop" -> OutputStatus.completed
        "length" -> OutputStatus.incomplete
        "content_filter" -> OutputStatus.filtered
        "tool_calls", "function_call" -> OutputStatus.requiresAction
        else -> OutputStatus.unknown
    }
}
