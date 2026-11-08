// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks request normalization and structural validation.
 *
 * The checks read the task and keep an unknown protocol and an unknown task
 * type. They do not read a credential or send a request.
 */
class NormalizeInteractionRequestTest {
    /**
     * Copies a request whose protocol and task type are outside the chat family.
     */
    @Test
    fun keepsAnUnknownProtocolAndTaskType() {
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = " model/a ",
            )
        val message =
            TextMessage(
                role = OpenIdentifier.of("message.vendor"),
                text = " hello ",
            )
        val task =
            ConversationTask(
                descriptor = TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                messages = listOf(message),
            )
        val access = ServiceAccess(endpoint = UriValue.absolute("https://vendor.example/v1"))
        val request = ModelRequest(target, task, access)

        val normalized = normalizeInteractionRequest(request)

        // The envelope is new. Target, task, access, text, and the unknown identifiers stay.
        val value = assertIs<ProcessingResult.Success<ModelRequest>>(normalized).value
        assertNotSame(request, value)
        assertSame(target, value.target)
        assertSame(task, value.task)
        assertSame(access, value.serviceAccess)
        val storedMessage = value.task.messages.single()
        assertEquals("task.vendor.custom", value.task.descriptor.type.value)
        assertEquals("protocol.vendor.custom", value.target.protocolId.value)
        assertEquals(" hello ", storedMessage.text)
        assertEquals("message.vendor", storedMessage.role.value)
        assertTrue(normalized.diagnostics.isEmpty())
    }

    /**
     * Accepts an inline image and an absolute HTTPS image that messages reference.
     */
    @Test
    fun acceptsReferencedInlineAndHttpsImages() {
        val inline =
            ImageArtifact.Inline(
                id = OpenIdentifier.of("artifact.inline"),
                bytes = ImmutableBytes.copyOf(byteArrayOf(1, 2, 3)),
                mediaType = "Image/PNG; charset=binary",
            )
        val remote =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.remote"),
                uri = UriValue.absolute("https://images.example/cat.png?size=1"),
            )
        val request =
            requestWith(
                artifacts = listOf(inline, remote),
                messages =
                    listOf(
                        TextMessage(
                            role = OpenIdentifier.of("message.user"),
                            text = "",
                            artifactId = inline.id,
                        ),
                        TextMessage(
                            role = OpenIdentifier.of("message.user"),
                            text = "next",
                            artifactId = remote.id,
                        ),
                    ),
            )

        val normalized = normalizeInteractionRequest(request)

        // Both sources are structurally readable, and the empty text is preserved.
        val value = assertIs<ProcessingResult.Success<ModelRequest>>(normalized).value
        val firstMessage = value.task.messages.first()
        assertEquals("", firstMessage.text)
        assertEquals(listOf(inline, remote), value.task.artifacts)
    }

    /**
     * Accepts a data-image URI without decoding its payload.
     */
    @Test
    fun acceptsADataImageUri() {
        val artifact =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.data"),
                uri = UriValue.absolute("data:image/svg+xml;base64,AAAA"),
            )
        val request = requestWith(listOf(artifact), listOf(reference(artifact.id)))

        val normalized = normalizeInteractionRequest(request)

        // The prefix is enough for this stage. The payload is not turned into bytes.
        val value = assertIs<ProcessingResult.Success<ModelRequest>>(normalized).value
        assertSame(artifact, value.task.artifacts.single())
    }

    /**
     * Rejects a repeated artifact id before considering references.
     */
    @Test
    fun rejectsADuplicateArtifactId() {
        val first =
            ImageArtifact.Inline(
                id = OpenIdentifier.of("artifact.same"),
                bytes = ImmutableBytes.EMPTY,
                mediaType = "image/png",
            )
        val second = first.copy(bytes = ImmutableBytes.copyOf(byteArrayOf(9)))
        val request = requestWith(listOf(first, second), listOf(reference(first.id)))

        val normalized = normalizeInteractionRequest(request)

        // The second occurrence is the failure. The message does not include the identifier text.
        val failure = assertIs<ProcessingResult.Failure>(normalized)
        assertEquals(ModelInteractionErrorCodes.DUPLICATE_ARTIFACT_ID, failure.error.code)
        assertEquals(InteractionPhase.validation, failure.error.phase)
        assertEquals("task.artifacts[1].id", failure.diagnostics.single().path)
        assertTrue(!failure.error.message.contains("artifact.same"))
    }

    /**
     * Rejects a message that names an artifact the request did not supply.
     */
    @Test
    fun rejectsAMissingArtifactReference() {
        val request =
            requestWith(
                artifacts = emptyList(),
                messages = listOf(reference(OpenIdentifier.of("artifact.missing"))),
            )

        val normalized = normalizeInteractionRequest(request)

        // The missing reference fails in validation and does not mention the identifier.
        val failure = assertIs<ProcessingResult.Failure>(normalized)
        assertEquals(ModelInteractionErrorCodes.ARTIFACT_REFERENCE_NOT_FOUND, failure.error.code)
        assertEquals(InteractionPhase.validation, failure.error.phase)
        assertEquals("task.messages[0].artifactId", failure.diagnostics.single().path)
        assertTrue(!failure.error.message.contains("artifact.missing"))
    }

    /**
     * Rejects an image that no message references.
     */
    @Test
    fun rejectsAnUnreferencedArtifact() {
        val artifact =
            ImageArtifact.Inline(
                id = OpenIdentifier.of("artifact.unused"),
                bytes = ImmutableBytes.EMPTY,
                mediaType = "image/gif",
            )
        val request =
            requestWith(
                artifacts = listOf(artifact),
                messages = listOf(TextMessage(OpenIdentifier.of("message.user"), "text")),
            )

        val normalized = normalizeInteractionRequest(request)

        // The unused image is a validation failure. Its bytes are not described.
        val failure = assertIs<ProcessingResult.Failure>(normalized)
        assertEquals(ModelInteractionErrorCodes.UNREFERENCED_ARTIFACT, failure.error.code)
        assertEquals("task.artifacts[0]", failure.diagnostics.single().path)
    }

    /**
     * Rejects inline bytes whose media type is not an image.
     */
    @Test
    fun rejectsANonImageInlineMediaType() {
        val artifact =
            ImageArtifact.Inline(
                id = OpenIdentifier.of("artifact.text"),
                bytes = ImmutableBytes.copyOf(byteArrayOf(1)),
                mediaType = "text/plain",
            )
        val request = requestWith(listOf(artifact), listOf(reference(artifact.id)))

        val normalized = normalizeInteractionRequest(request)

        // The source is inline, so the failure names the media type rather than a URI.
        val failure = assertIs<ProcessingResult.Failure>(normalized)
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_MESSAGE_CONTENT, failure.error.code)
        assertEquals("task.artifacts[0].mediaType", failure.diagnostics.single().path)
    }

    /**
     * Rejects a relative URI, userinfo, and a data URI that is not an image.
     */
    @Test
    fun rejectsUnreadableImageUris() {
        val relative =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.relative"),
                uri = UriValue.relative("cat.png"),
            )
        val userinfo =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.userinfo"),
                uri = UriValue.absolute("https://user:secret@images.example/cat.png"),
            )
        val file =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.file"),
                uri = UriValue.absolute("file:///tmp/cat.png"),
            )
        val dataText =
            ImageArtifact.Uri(
                id = OpenIdentifier.of("artifact.data-text"),
                uri = UriValue.absolute("data:text/plain;base64,AAAA"),
            )

        // Each source fails on its own. The failure text must not repeat the URI.
        assertUnsupportedSource(requestWith(listOf(relative), listOf(reference(relative.id))), "cat.png")
        assertUnsupportedSource(
            requestWith(listOf(userinfo), listOf(reference(userinfo.id))),
            "secret",
        )
        assertUnsupportedSource(requestWith(listOf(file), listOf(reference(file.id))), "file:")
        assertUnsupportedSource(requestWith(listOf(dataText), listOf(reference(dataText.id))), "AAAA")
    }

    /**
     * Builds a request with one custom task type and the supplied images and messages.
     */
    private fun requestWith(
        artifacts: List<ImageArtifact>,
        messages: List<TextMessage>,
    ): ModelRequest {
        // The protocol and task type are intentionally outside the chat family.
        val target =
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("protocol.vendor.custom"),
                modelName = "model-a",
            )
        val task =
            ConversationTask(
                descriptor = TaskDescriptor(OpenIdentifier.of("task.vendor.custom")),
                messages = messages,
                artifacts = artifacts,
            )
        return ModelRequest(target, task)
    }

    /**
     * Returns a user message that references [artifactId].
     */
    private fun reference(artifactId: OpenIdentifier): TextMessage {
        // The text is empty so the reference, not the text, is what the check reads.
        return TextMessage(
            role = OpenIdentifier.of("message.user"),
            text = "",
            artifactId = artifactId,
        )
    }

    /**
     * Asserts that [request] fails as an unsupported image source and hides [forbiddenText].
     */
    private fun assertUnsupportedSource(
        request: ModelRequest,
        forbiddenText: String,
    ) {
        // The code and path identify the source. The message must not echo the URI.
        val failure = assertIs<ProcessingResult.Failure>(normalizeInteractionRequest(request))
        val diagnostic = failure.diagnostics.single()
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE, failure.error.code)
        assertEquals(InteractionPhase.validation, failure.error.phase)
        assertEquals("task.artifacts[0].uri", diagnostic.path)
        assertTrue(!failure.error.message.contains(forbiddenText))
        assertTrue(!diagnostic.message.contains(forbiddenText))
    }
}
