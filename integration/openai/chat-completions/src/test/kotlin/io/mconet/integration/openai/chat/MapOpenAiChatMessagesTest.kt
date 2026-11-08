// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class MapOpenAiChatMessagesTest {
    @Test
    fun writesInlineBytesAsADataUri() {
        val bytes = byteArrayOf(1, 2, 3)
        val image =
            ImageArtifact.Inline(
                id = OpenIdentifier.of("artifact.inline"),
                bytes = ImmutableBytes.copyOf(bytes),
                mediaType = "image/png",
            )
        val success =
            assertIs<ProcessingResult.Success<JsonValue>>(
                mapOpenAiChatMessages(
                    messages =
                        listOf(
                            TextMessage(
                                role = OpenIdentifier.of("message.user"),
                                text = " hello ",
                                artifactId = image.id,
                            ),
                        ),
                    artifacts = listOf(image),
                ),
            )
        val message = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(success.value).values.single())
        val parts = assertIs<JsonValue.ArrayValue>(message["content"])
        val imagePart = assertIs<JsonValue.ObjectValue>(parts.values[1])
        val imageUrl = assertIs<JsonValue.ObjectValue>(imagePart["image_url"])
        val expected = "data:image/png;base64,${Base64.getEncoder().encodeToString(bytes)}"
        assertEquals(JsonValue.StringValue(expected), imageUrl["url"])
        assertEquals(JsonValue.StringValue(" hello "), assertIs<JsonValue.ObjectValue>(parts.values[0])["text"])
        assertFalse(
            assertIs<ProcessingResult.Failure>(
                mapOpenAiChatMessages(
                    messages =
                        listOf(
                            TextMessage(
                                role = OpenIdentifier.of("message.user"),
                                text = " hello ",
                                artifactId = OpenIdentifier.of("artifact.missing"),
                            ),
                        ),
                    artifacts = listOf(image),
                ),
            ).error.message.contains("data:image/png"),
        )
    }

    @Test
    fun copiesAnAbsoluteUriAndRejectsARelativeOne() {
        val remote =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.remote"),
                uri = UriValue.absolute("https://example.test/cat.png"),
            )
        val relative =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.relative"),
                uri = UriValue.relative("cat.png"),
            )
        val copied =
            assertIs<ProcessingResult.Success<JsonValue>>(
                mapOpenAiChatMessages(
                    messages =
                        listOf(
                            TextMessage(
                                role = OpenIdentifier.of("message.user"),
                                text = "see",
                                artifactId = remote.id,
                            ),
                        ),
                    artifacts = listOf(remote),
                ),
            )
        val message = assertIs<JsonValue.ObjectValue>(assertIs<JsonValue.ArrayValue>(copied.value).values.single())
        val imageUrl =
            assertIs<JsonValue.ObjectValue>(
                assertIs<JsonValue.ObjectValue>(
                    assertIs<JsonValue.ArrayValue>(message["content"]).values[1],
                )["image_url"],
            )
        assertEquals(JsonValue.StringValue("https://example.test/cat.png"), imageUrl["url"])
        val rejected =
            mapOpenAiChatMessages(
                messages =
                    listOf(
                        TextMessage(
                            role = OpenIdentifier.of("message.user"),
                            text = "see",
                            artifactId = relative.id,
                        ),
                    ),
                artifacts = listOf(relative),
            )
        assertEquals(
            ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
            assertIs<ProcessingResult.Failure>(rejected).error.code,
        )
    }
}
