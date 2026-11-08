// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.JsonValue

/**
 * Returns a non-negative safe choice index, or zero when the field cannot be used.
 *
 * A missing index addresses the first choice. An unusable number does too, so
 * the assembled document still has an integer index.
 */
internal fun choiceIndex(choice: JsonValue.ObjectValue): Long {
    val number = choice["index"] as? JsonValue.NumberValue ?: return 0
    return safeIndex(number) ?: 0
}

/**
 * Returns the tool-call index.
 *
 * A missing index is the first call. A present index that is not a
 * non-negative safe integer rejects the stream, so two calls cannot be merged
 * by accident.
 */
internal fun toolIndex(call: JsonValue.ObjectValue): Long {
    val field = call["index"] ?: return 0
    val number = field as? JsonValue.NumberValue
    val index = number?.let(::safeIndex)
    if (index == null) {
        streamInvalidPayload()
    }
    return index
}

/**
 * Returns usage limited to the three finite token counts, or null when none are present.
 *
 * The reported total is copied. It is not computed from the other counts.
 */
internal fun finiteUsage(value: JsonValue.ObjectValue?): JsonValue.ObjectValue? {
    if (value == null) {
        return null
    }
    val members = ArrayList<Pair<String, JsonValue>>()
    for (name in TOKEN_COUNTS) {
        val count = value[name] as? JsonValue.NumberValue
        if (count != null) {
            members.add(name to count)
        }
    }
    if (members.isEmpty()) {
        return null
    }
    return JsonValue.ObjectValue.of(members)
}

/**
 * Returns [number] when it is a non-negative safe integer.
 */
private fun safeIndex(number: JsonValue.NumberValue): Long? {
    val index = number.canonical.toLongOrNull() ?: return null
    if (index < 0 || index > MAX_SAFE_INTEGER) {
        return null
    }
    return index
}

/** Largest index that remains a JSON safe integer. */
private const val MAX_SAFE_INTEGER: Long = 9007199254740991L

/** Usage members copied into the aggregated response. */
private val TOKEN_COUNTS: List<String> = listOf("prompt_tokens", "completion_tokens", "total_tokens")
