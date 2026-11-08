// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.spi.ErasedRuntimeValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs

class OpenAiChatServerStreamReaderTest {
    @Test
    fun joinsSseFramesAcrossASplitCharacter() {
        val line = "data: {\"id\":\"r1\",\"model\":\"qwen\",\"choices\":[{\"index\":0,\"delta\":{\"content\":\"你\"}}]}\r\n"
        val bytes = line.toByteArray(Charsets.UTF_8)
        val splitAt = bytes.indexOf(0xE4.toByte()) + 1
        val fragments = ArrayList<String>()
        val payload =
            read(
                flow {
                    emit(ImmutableBytes.copyOf(bytes.copyOfRange(0, splitAt)))
                    emit(ImmutableBytes.copyOf(bytes.copyOfRange(splitAt, bytes.size)))
                    emit(ImmutableBytes.copyOf(": keep-alive\n".toByteArray()))
                    emit(
                        ImmutableBytes.copyOf(
                            "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"好\"},\"finish_reason\":\"stop\"}]}\n".toByteArray(),
                        ),
                    )
                    emit(ImmutableBytes.copyOf("data: [DONE]".toByteArray()))
                },
                fragments,
            )
        val body = assertIs<JsonValue.ObjectValue>(payload.value)
        val choice = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(body["choices"]).values.single())
        val message = assertIs<JsonValue.ObjectValue>(choice["message"])
        assertEquals(listOf("你", "好"), fragments)
        assertEquals(JsonValue.StringValue("你好"), message["content"])
        assertEquals(JsonValue.StringValue("r1"), body["id"])
        assertEquals(JsonValue.StringValue("qwen"), body["model"])
        assertEquals(JsonValue.StringValue("stop"), choice["finish_reason"])
        assertEquals("protocol.openai.chat-response", payload.typeId.value)
    }

    @Test
    fun accumulatesToolCallFragments() {
        val fragments = ArrayList<String>()
        val payload =
            read(
                flow {
                    val opening = "{\"id\":\"call-1\",\"function\":{\"name\":\"lookup\",\"arguments\":\"{\"}}"
                    val closing = "{\"function\":{\"arguments\":\"}\"}}"
                    emit(ImmutableBytes.copyOf(toolLine(opening).toByteArray()))
                    emit(ImmutableBytes.copyOf(toolLine(closing).toByteArray()))
                },
                fragments,
            )
        val body = assertIs<JsonValue.ObjectValue>(payload.value)
        val choice = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(body["choices"]).values.single())
        val message = assertIs<JsonValue.ObjectValue>(choice["message"])
        val call = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(message["tool_calls"]).values.single())
        val function = assertIs<JsonValue.ObjectValue>(call["function"])
        assertEquals(JsonValue.Null, message["content"])
        assertEquals(JsonValue.StringValue("call-1"), call["id"])
        assertEquals(JsonValue.StringValue("lookup"), function["name"])
        assertEquals(JsonValue.StringValue("{}"), function["arguments"])
        assertEquals(JsonValue.StringValue("tool_calls"), choice["finish_reason"])
        assertEquals(emptyList(), fragments)
    }

    @Test
    fun rejectsOversizedAndFailedEvents() {
        val wide = "data: " + "x".repeat(20)
        val frame =
            assertFailsWith<ModelInteractionException> {
                read(flow { emit(ImmutableBytes.copyOf("$wide\n".toByteArray())) }, ArrayList(), maxFrameBytes = 8)
            }
        val body =
            assertFailsWith<ModelInteractionException> {
                read(
                    flow {
                        emit(ImmutableBytes.copyOf("data: {}\n".toByteArray()))
                        emit(ImmutableBytes.copyOf("data: {}\n".toByteArray()))
                    },
                    ArrayList(),
                    maxBodyBytes = 8,
                )
            }
        val service =
            assertFailsWith<ModelInteractionException> {
                read(
                    flow { emit(ImmutableBytes.copyOf("data: {\"error\":{\"message\":\"secret\"}}\n".toByteArray())) },
                    ArrayList(),
                )
            }
        assertEquals(ModelInteractionErrorCodes.STREAMING_FRAME_TOO_LARGE, frame.error.code)
        assertEquals(ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE, body.error.code)
        assertEquals(ModelInteractionErrorCodes.STREAM_SERVICE_ERROR, service.error.code)
        assertFalse(frame.error.message.contains("xxxx"))
        assertFalse(service.error.message.contains("secret"))
    }

    @Test
    fun readsABufferedJsonBodyOnce() {
        val fragments = ArrayList<String>()
        val payload =
            read(
                flow {
                    emit(ImmutableBytes.copyOf("{\"choices\":[{\"message\":{\"content\":\"ab\"".toByteArray()))
                    emit(ImmutableBytes.copyOf(",\"content\":\"plain\"}}]}".toByteArray()))
                },
                fragments,
            )
        val body = assertIs<JsonValue.ObjectValue>(payload.value)
        val choice = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(body["choices"]).values.single())
        val message = assertIs<JsonValue.ObjectValue>(choice["message"])
        assertEquals(listOf("plain"), fragments)
        assertEquals(JsonValue.StringValue("plain"), message["content"])
    }

    @Test
    fun rejectsUnusableToolCallsAndMalformedBytes() {
        val negative = toolLine("{\"index\":-1,\"id\":\"c\",\"function\":{\"name\":\"lookup\"}}")
        val unnamed = toolLine("{\"id\":\"c\",\"function\":{\"arguments\":\"{}\"}}")
        val illegal =
            assertFailsWith<ModelInteractionException> {
                read(flow { emit(ImmutableBytes.copyOf(negative.toByteArray())) }, ArrayList())
            }
        val incomplete =
            assertFailsWith<ModelInteractionException> {
                read(flow { emit(ImmutableBytes.copyOf(unnamed.toByteArray())) }, ArrayList())
            }
        val malformed =
            assertFailsWith<ModelInteractionException> {
                read(flow { emit(ImmutableBytes.copyOf(byteArrayOf(0xff.toByte()))) }, ArrayList())
            }
        assertEquals(ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD, illegal.error.code)
        assertEquals(ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD, incomplete.error.code)
        assertEquals(ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD, malformed.error.code)
        assertFalse(illegal.error.message.contains("-1"))
    }

    @Test
    fun acceptsADataLineAtTheFrameLimit() {
        val payload =
            read(
                flow { emit(ImmutableBytes.copyOf("data: {}\n".toByteArray())) },
                ArrayList(),
                maxFrameBytes = 8,
            )
        val body = assertIs<JsonValue.ObjectValue>(payload.value)
        val choice = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(body["choices"]).values.single())
        val message = assertIs<JsonValue.ObjectValue>(choice["message"])
        assertEquals(JsonValue.StringValue(""), message["content"])
        assertEquals(JsonValue.StringValue("stop"), choice["finish_reason"])
    }
}

private fun read(
    frames: Flow<ImmutableBytes>,
    fragments: MutableList<String>,
    maxBodyBytes: Long = 10_000,
    maxFrameBytes: Long = 10_000,
): ErasedRuntimeValue =
    runBlocking {
        OpenAiChatServerStreamReader().read(frames, maxBodyBytes, maxFrameBytes) { text ->
            fragments.add(text)
        }
    }

private fun toolLine(call: String): String = "data: {\"choices\":[{\"delta\":{\"tool_calls\":[$call]}}]}\n"
