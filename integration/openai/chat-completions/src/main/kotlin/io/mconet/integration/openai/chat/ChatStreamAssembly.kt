// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.JsonValue

/**
 * Accumulates chat-completion events into one success object.
 *
 * The first non-whitespace character selects the body. `{` keeps the text as
 * one JSON document. Anything else is SSE: lines end at `\n`, a trailing `\r`
 * is removed, and a line that is still open when the frames end is kept.
 */
internal class ChatStreamAssembly {
    private var buffer: String = ""
    private var mode: Mode = Mode.UNKNOWN
    private val choices: MutableMap<Long, Choice> = LinkedHashMap()
    private var responseId: String? = null
    private var modelName: String? = null
    private var usage: JsonValue.ObjectValue? = null

    /**
     * Adds [text] and applies every SSE line that is now complete.
     *
     * A JSON body is only stored. Its text is reported when the frames end.
     */
    fun append(
        text: String,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ) {
        buffer += text
        if (mode == Mode.UNKNOWN) {
            val start = buffer.trimStart()
            if (start.isEmpty()) {
                return
            }
            mode = if (start.startsWith("{")) Mode.JSON else Mode.SSE
        }
        if (mode == Mode.SSE) {
            consume(maxFrameBytes, onText)
        }
    }

    /**
     * Returns the aggregated chat object after [tail] is included.
     *
     * An SSE body that never named a choice still contains one empty assistant
     * choice, so the success parser receives a document it can read.
     */
    fun finish(
        tail: String,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): JsonValue {
        append(tail, maxFrameBytes, onText)
        if (mode == Mode.SSE) {
            buffer += "\n"
            consume(maxFrameBytes, onText)
            return completion()
        }
        return jsonDocument(onText)
    }

    /**
     * Applies complete lines and leaves the unfinished tail in [buffer].
     */
    private fun consume(
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ) {
        val lines = ArrayList<String>()
        var start = 0
        var cursor = 0
        while (cursor < buffer.length) {
            if (buffer[cursor] == '\n') {
                lines.add(buffer.substring(start, cursor))
                start = cursor + 1
            }
            cursor += 1
        }
        buffer = buffer.substring(start)
        for (line in lines) {
            applyLine(line, maxFrameBytes, onText)
        }
    }

    /**
     * Applies one physical line.
     *
     * Blank lines, comment lines, and lines that do not carry `data:` are
     * ignored. `[DONE]` ends the event without adding text.
     */
    private fun applyLine(
        line: String,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ) {
        val trimmed = if (line.endsWith("\r")) line.dropLast(1) else line
        val ignored = trimmed.isEmpty() || trimmed.startsWith(":")
        if (ignored || !trimmed.startsWith("data:")) {
            return
        }
        val encoded = trimmed.toByteArray(Charsets.UTF_8).size.toLong()
        if (encoded > maxFrameBytes) {
            streamFrameTooLarge()
        }
        val data = trimmed.substring(DATA_PREFIX.length).trim()
        if (data == DONE) {
            return
        }
        val record = parseChatStreamObject(data)
        if (record[ERROR] is JsonValue.ObjectValue) {
            streamServiceError()
        }
        val id = (record[ID] as? JsonValue.StringValue)?.value
        if (id != null) {
            responseId = id
        }
        val model = (record[MODEL] as? JsonValue.StringValue)?.value
        if (model != null) {
            modelName = model
        }
        val reported = finiteUsage(record[USAGE] as? JsonValue.ObjectValue)
        if (reported != null) {
            usage = reported
        }
        applyChoices(record, onText)
    }

    /**
     * Adds choice fragments from [record] in array order.
     *
     * A missing or unusable choice index addresses the first choice. Only a
     * non-empty string fragment is reported.
     */
    private fun applyChoices(
        record: JsonValue.ObjectValue,
        onText: (String) -> Unit,
    ) {
        val listed = record[CHOICES] as? JsonValue.ArrayValue ?: return
        for (item in listed.values) {
            val choice = item as? JsonValue.ObjectValue ?: continue
            val current = choices.getOrPut(choiceIndex(choice)) { Choice() }
            val delta = choice[DELTA] as? JsonValue.ObjectValue
            val fragment = (delta?.get(CONTENT) as? JsonValue.StringValue)?.value
            if (fragment != null && fragment.isNotEmpty()) {
                current.content += fragment
                onText(fragment)
            }
            appendTools(current, delta?.get(TOOL_CALLS))
            val finish = (choice[FINISH_REASON] as? JsonValue.StringValue)?.value
            if (finish != null && finish.isNotEmpty()) {
                current.finishReason = finish
            }
        }
    }

    /**
     * Appends function-call fragments.
     *
     * The first non-empty id and name stay. Argument text is concatenated and
     * is not parsed. A missing index addresses the first call. A present index
     * that is not a non-negative safe integer is rejected.
     */
    private fun appendTools(
        choice: Choice,
        value: JsonValue?,
    ) {
        val calls = value as? JsonValue.ArrayValue ?: return
        for (item in calls.values) {
            val call = item as? JsonValue.ObjectValue ?: streamInvalidPayload()
            val current = choice.toolCalls.getOrPut(toolIndex(call)) { ToolCall() }
            val id = (call[ID] as? JsonValue.StringValue)?.value
            if (current.id == null && id != null && id.isNotEmpty()) {
                current.id = id
            }
            val function = call[FUNCTION] as? JsonValue.ObjectValue
            val name = (function?.get(NAME) as? JsonValue.StringValue)?.value
            if (current.name == null && name != null && name.isNotEmpty()) {
                current.name = name
            }
            val arguments = (function?.get(ARGUMENTS) as? JsonValue.StringValue)?.value
            if (arguments != null) {
                current.arguments += arguments
            }
        }
    }

    /**
     * Returns the non-stream chat object.
     *
     * Choices are ordered by index. A call that never received an id or a name
     * rejects the stream instead of being dropped.
     */
    private fun completion(): JsonValue {
        val indexes = if (choices.isEmpty()) listOf(0L) else choices.keys.sorted()
        val wireChoices =
            indexes.map { index ->
                val choice = choices[index] ?: Choice()
                val calls = wireCalls(choice)
                val content =
                    if (calls != null && choice.content.isEmpty()) {
                        JsonValue.Null
                    } else {
                        JsonValue.StringValue(choice.content)
                    }
                val message = ArrayList<Pair<String, JsonValue>>()
                message.add(ROLE to JsonValue.StringValue(ASSISTANT))
                message.add(CONTENT to content)
                if (calls != null) {
                    message.add(TOOL_CALLS to calls)
                }
                val reason = choice.finishReason ?: if (calls != null) TOOL_CALLS_REASON else STOP_REASON
                JsonValue.ObjectValue.of(
                    listOf(
                        INDEX to JsonValue.NumberValue.of(index),
                        MESSAGE to JsonValue.ObjectValue.of(message),
                        FINISH_REASON to JsonValue.StringValue(reason),
                    ),
                )
            }
        val members = ArrayList<Pair<String, JsonValue>>()
        members.add(CHOICES to JsonValue.ArrayValue.of(wireChoices))
        responseId?.let { members.add(ID to JsonValue.StringValue(it)) }
        modelName?.let { members.add(MODEL to JsonValue.StringValue(it)) }
        usage?.let { members.add(USAGE to it) }
        return JsonValue.ObjectValue.of(members)
    }

    /**
     * Returns function calls in index order, or null when this choice requested none.
     *
     * A call that never received an id or a name rejects the stream.
     */
    private fun wireCalls(choice: Choice): JsonValue.ArrayValue? {
        if (choice.toolCalls.isEmpty()) {
            return null
        }
        val calls =
            choice.toolCalls.keys.sorted().map { index ->
                val call = choice.toolCalls.getValue(index)
                val id = call.id
                val name = call.name
                if (id == null || name == null) {
                    streamInvalidPayload()
                }
                JsonValue.ObjectValue.of(
                    listOf(
                        ID to JsonValue.StringValue(id),
                        TYPE to JsonValue.StringValue(FUNCTION_TYPE),
                        FUNCTION to
                            JsonValue.ObjectValue.of(
                                listOf(
                                    NAME to JsonValue.StringValue(name),
                                    ARGUMENTS to JsonValue.StringValue(call.arguments),
                                ),
                            ),
                    ),
                )
            }
        return JsonValue.ArrayValue.of(calls)
    }

    /**
     * Returns the parsed JSON body and reports its first text, when that text is a string.
     */
    private fun jsonDocument(onText: (String) -> Unit): JsonValue {
        val parsed = parseChatStreamObject(buffer.trim())
        val listed = parsed[CHOICES] as? JsonValue.ArrayValue
        val first = listed?.values?.firstOrNull() as? JsonValue.ObjectValue
        val message = first?.get(MESSAGE) as? JsonValue.ObjectValue
        val content = (message?.get(CONTENT) as? JsonValue.StringValue)?.value
        if (content != null && content.isNotEmpty()) {
            onText(content)
        }
        return parsed
    }

    private enum class Mode {
        UNKNOWN,
        JSON,
        SSE,
    }

    private class Choice {
        var content: String = ""
        var finishReason: String? = null
        val toolCalls: MutableMap<Long, ToolCall> = LinkedHashMap()
    }

    private class ToolCall {
        var id: String? = null
        var name: String? = null
        var arguments: String = ""
    }

    private companion object {
        const val DATA_PREFIX: String = "data:"
        const val DONE: String = "[DONE]"
        const val ERROR: String = "error"
        const val ID: String = "id"
        const val MODEL: String = "model"
        const val USAGE: String = "usage"
        const val CHOICES: String = "choices"
        const val INDEX: String = "index"
        const val DELTA: String = "delta"
        const val CONTENT: String = "content"
        const val TOOL_CALLS: String = "tool_calls"
        const val FINISH_REASON: String = "finish_reason"
        const val FUNCTION: String = "function"
        const val NAME: String = "name"
        const val ARGUMENTS: String = "arguments"
        const val ROLE: String = "role"
        const val MESSAGE: String = "message"
        const val ASSISTANT: String = "assistant"
        const val TOOL_CALLS_REASON: String = "tool_calls"
        const val STOP_REASON: String = "stop"
        const val TYPE: String = "type"
        const val FUNCTION_TYPE: String = "function"
    }
}
