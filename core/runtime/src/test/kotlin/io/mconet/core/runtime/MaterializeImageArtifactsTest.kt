// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.Authorization
import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImageArtifact
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ImageSourceResponse
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.testing.FakeAuthorizationHandler
import io.mconet.testing.FakeImageSourceReader
import io.mconet.testing.FakeTaskProtocolAdapter
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/**
 * Checks that request images become inline bytes before a credential is read.
 */
class MaterializeImageArtifactsTest {
    /**
     * An empty catalog returns without calling the image reader.
     */
    @Test
    fun leavesAnEmptyCatalogUnread() {
        val reader = FakeImageSourceReader { _, _ -> error("An empty catalog must not be read.") }
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val request = request()
        val prepared =
            runBlocking {
                prepareInteraction(
                    request,
                    ready(handler),
                    InteractionMode.unary,
                    ModelClientConfiguration(imageSourceReader = reader),
                    componentSources = suppliedComponents(),
                )
            }
        // The caller's catalog stays empty. Authorization runs only after that check.
        val artifacts = prepared.request.task.artifacts
        assertTrue(artifacts.isEmpty())
        assertEquals(0, reader.reads().size)
        assertEquals(1, handler.applications().size)
    }

    /**
     * Inline bytes are copied and stay under the caller's identity.
     */
    @Test
    fun copiesInlineBytesWithoutReading() {
        val reader = FakeImageSourceReader { _, _ -> error("Inline bytes must not be fetched.") }
        val original = ImmutableBytes.copyOf(byteArrayOf(1, 2, 3))
        val imageId = OpenIdentifier.of("artifact.inline")
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(
                        listOf(ImageArtifact.Inline(imageId, original, "image/png")),
                        listOf(message(imageId)),
                    ),
                    ready(),
                    InteractionMode.unary,
                    ModelClientConfiguration(imageSourceReader = reader),
                    componentSources = suppliedComponents(),
                )
            }
        val artifacts = prepared.request.task.artifacts
        val stored = assertIs<ImageArtifact.Inline>(artifacts.single())
        // The copy is a different snapshot with the same id, type, and bytes.
        assertEquals(imageId, stored.id)
        assertEquals("image/png", stored.mediaType)
        assertNotSame(original, stored.bytes)
        assertContentEquals(original.toByteArray(), stored.bytes.toByteArray())
        assertEquals(0, reader.reads().size)
    }

    /**
     * An inline image over the ceiling fails before any reader or credential use.
     */
    @Test
    fun rejectsAnInlineImageOverTheCeiling() {
        val imageId = OpenIdentifier.of("artifact.large")
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(
                            listOf(ImageArtifact.Inline(imageId, ImmutableBytes.copyOf(byteArrayOf(1, 2)), "image/png")),
                            listOf(message(imageId)),
                        ),
                        ready(handler),
                        InteractionMode.unary,
                        ModelClientConfiguration(maxImageBytes = 1),
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.ARTIFACT_TOO_LARGE, error.error.code)
        assertEquals(ErrorCategory.invalidRequest, error.error.category)
        assertEquals(InteractionPhase.validation, error.error.phase)
        assertEquals("Inline image exceeds the byte limit.", error.error.message)
        assertEquals(0, handler.applications().size)
    }

    /**
     * A data URI is decoded locally and does not use the image reader.
     */
    @Test
    fun decodesADataImageLocally() {
        val reader = FakeImageSourceReader { _, _ -> error("A data URI must not be fetched.") }
        val png = pngBytes()
        val imageId = OpenIdentifier.of("artifact.data")
        val uri = UriValue.parse("data:image/png;base64,${Base64.Default.encode(png)}")!!
        val source = request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId)))
        val prepared =
            runBlocking {
                prepareInteraction(
                    source,
                    ready(),
                    InteractionMode.unary,
                    ModelClientConfiguration(imageSourceReader = reader),
                    componentSources = suppliedComponents(),
                )
            }
        val artifacts = prepared.request.task.artifacts
        val stored = assertIs<ImageArtifact.Inline>(artifacts.single())
        assertEquals(imageId, stored.id)
        assertEquals("image/png", stored.mediaType)
        assertContentEquals(png, stored.bytes.toByteArray())
        assertEquals(0, reader.reads().size)
        assertIs<ImageArtifact.Uri>(source.task.artifacts.single())
    }

    /**
     * A data payload with whitespace is rejected without repeating the payload.
     */
    @Test
    fun rejectsADataImageThatIsNotBase64() {
        val imageId = OpenIdentifier.of("artifact.broken")
        val uri = UriValue.parse("data:image/png;base64,abc")!!
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId))),
                        ready(),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE, error.error.code)
        assertEquals(InteractionPhase.validation, error.error.phase)
        assertEquals("Image data URI could not be decoded.", error.error.message)
        assertTrue(!error.error.message.contains("abc"))
    }

    /**
     * A remote image without a reader fails before a credential is applied.
     */
    @Test
    fun rejectsARemoteImageWhenNoReaderIsConfigured() {
        val imageId = OpenIdentifier.of("artifact.remote")
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val uri = UriValue.parse("https://images.example/photo.png")!!
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId))),
                        ready(handler),
                        InteractionMode.unary,
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.COMPONENT_NOT_FOUND, error.error.code)
        assertEquals(ErrorCategory.invalidComponentConfiguration, error.error.category)
        assertEquals(InteractionPhase.resolution, error.error.phase)
        assertEquals("No image source reader is available.", error.error.message)
        assertTrue(!error.error.message.contains("images.example"))
        assertEquals(0, handler.applications().size)
    }

    /**
     * A fetched image keeps an image Content-Type and the artifact id.
     */
    @Test
    fun readsARemoteImageThroughTheConfiguredReader() {
        val png = pngBytes()
        val imageId = OpenIdentifier.of("artifact.remote")
        val uri = UriValue.parse("https://images.example/photo.png")!!
        val source = request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId)))
        val handler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key"))
        val reader =
            FakeImageSourceReader { _, maxBytes ->
                assertEquals(20L * 1024L * 1024L, maxBytes)
                ImageSourceResponse(
                    ImmutableBytes.copyOf(png),
                    "image/png; charset=binary",
                    "https://cdn.example/photo.png",
                )
            }
        val prepared =
            runBlocking {
                prepareInteraction(
                    source,
                    ready(handler),
                    InteractionMode.unary,
                    ModelClientConfiguration(imageSourceReader = reader),
                    componentSources = suppliedComponents(),
                )
            }
        val artifacts = prepared.request.task.artifacts
        val stored = assertIs<ImageArtifact.Inline>(artifacts.single())
        assertEquals(imageId, stored.id)
        assertEquals("image/png", stored.mediaType)
        assertContentEquals(png, stored.bytes.toByteArray())
        assertEquals(listOf("https://images.example/photo.png" to 20L * 1024L * 1024L), reader.reads())
        assertIs<ImageArtifact.Uri>(source.task.artifacts.single())
        // The reader finished before the handler. The handler runs once after the image is stored.
        assertEquals(1, handler.applications().size)
    }

    /**
     * A non-image Content-Type is rejected and is not relabeled by a signature.
     */
    @Test
    fun rejectsANonImageContentType() {
        val imageId = OpenIdentifier.of("artifact.html")
        val uri = UriValue.parse("https://images.example/page")!!
        val reader =
            FakeImageSourceReader { _, _ ->
                ImageSourceResponse(ImmutableBytes.copyOf(pngBytes()), "text/html", "https://images.example/page")
            }
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId))),
                        ready(),
                        InteractionMode.unary,
                        ModelClientConfiguration(imageSourceReader = reader),
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE, error.error.code)
        assertEquals(InteractionPhase.validation, error.error.phase)
        assertEquals("Image response Content-Type is not an image media type.", error.error.message)
        assertTrue(!error.error.message.contains("text/html"))
    }

    /**
     * A missing Content-Type uses a recognized image signature.
     */
    @Test
    fun usesTheSignatureWhenContentTypeIsMissing() {
        val imageId = OpenIdentifier.of("artifact.signed")
        val uri = UriValue.parse("https://images.example/photo")!!
        val reader =
            FakeImageSourceReader { _, _ ->
                ImageSourceResponse(ImmutableBytes.copyOf(pngBytes()), null, "https://images.example/photo")
            }
        val prepared =
            runBlocking {
                prepareInteraction(
                    request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId))),
                    ready(),
                    InteractionMode.unary,
                    ModelClientConfiguration(imageSourceReader = reader),
                    componentSources = suppliedComponents(),
                )
            }
        val artifacts = prepared.request.task.artifacts
        val stored = assertIs<ImageArtifact.Inline>(artifacts.single())
        assertEquals("image/png", stored.mediaType)
    }

    /**
     * A missing Content-Type and an unrecognized signature are not stored.
     */
    @Test
    fun rejectsBytesWithNoImageType() {
        val imageId = OpenIdentifier.of("artifact.unknown")
        val uri = UriValue.parse("https://images.example/file")!!
        val reader =
            FakeImageSourceReader { _, _ ->
                ImageSourceResponse(ImmutableBytes.copyOf(byteArrayOf(1, 2, 3, 4)), null, "https://images.example/file")
            }
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId))),
                        ready(),
                        InteractionMode.unary,
                        ModelClientConfiguration(imageSourceReader = reader),
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE, error.error.code)
        assertEquals(InteractionPhase.validation, error.error.phase)
        assertEquals("Image response has no image media type.", error.error.message)
    }

    /**
     * Bytes over the ceiling are not stored.
     */
    @Test
    fun rejectsARemoteImageOverTheCeiling() {
        val imageId = OpenIdentifier.of("artifact.remote-large")
        val uri = UriValue.parse("https://images.example/photo.png")!!
        val reader =
            FakeImageSourceReader { _, _ ->
                ImageSourceResponse(ImmutableBytes.copyOf(byteArrayOf(1, 2)), "image/png", "https://images.example/photo.png")
            }
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId))),
                        ready(),
                        InteractionMode.unary,
                        ModelClientConfiguration(imageSourceReader = reader, maxImageBytes = 1),
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.ARTIFACT_TOO_LARGE, error.error.code)
        assertEquals("Image URI exceeds the byte limit.", error.error.message)
        assertEquals(1, reader.reads().size)
    }

    /**
     * A reader failure is an unreadable source and does not repeat the URI.
     */
    @Test
    fun reportsAnUnreadableRemoteImageAsTransport() {
        val imageId = OpenIdentifier.of("artifact.down")
        val uri = UriValue.parse("https://images.example/secret-photo")!!
        val reader = FakeImageSourceReader { _, _ -> error("https://images.example/secret-photo") }
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(listOf(ImageArtifact.Uri(imageId, uri)), listOf(message(imageId))),
                        ready(),
                        InteractionMode.unary,
                        ModelClientConfiguration(imageSourceReader = reader),
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.ARTIFACT_SOURCE_UNREADABLE, error.error.code)
        assertEquals(ErrorCategory.network, error.error.category)
        assertEquals(InteractionPhase.transport, error.error.phase)
        assertEquals("Image URI could not be fetched.", error.error.message)
        assertTrue(!error.error.message.contains("secret-photo"))
    }

    /**
     * The first failed image stops the catalog.
     */
    @Test
    fun stopsAtTheFirstFailedImage() {
        val first = OpenIdentifier.of("artifact.first")
        val second = OpenIdentifier.of("artifact.second")
        var reads = 0
        val reader =
            FakeImageSourceReader { _, _ ->
                reads += 1
                error("down")
            }
        assertFailsWith<ModelInteractionException> {
            runBlocking {
                prepareInteraction(
                    request(
                        listOf(
                            ImageArtifact.Uri(first, UriValue.parse("https://images.example/a")!!),
                            ImageArtifact.Uri(second, UriValue.parse("https://images.example/b")!!),
                        ),
                        listOf(message(first), message(second)),
                    ),
                    ready(),
                    InteractionMode.unary,
                    ModelClientConfiguration(imageSourceReader = reader),
                    componentSources = suppliedComponents(),
                )
            }
        }
        assertEquals(1, reads)
    }

    /**
     * Cancellation from the reader is not rewritten as an image failure.
     */
    @Test
    fun rethrowsCancellationFromTheReader() {
        val imageId = OpenIdentifier.of("artifact.cancel")
        val reader = FakeImageSourceReader { _, _ -> throw CancellationException("stopped") }
        assertFailsWith<CancellationException> {
            runBlocking {
                prepareInteraction(
                    request(
                        listOf(ImageArtifact.Uri(imageId, UriValue.parse("https://images.example/a")!!)),
                        listOf(message(imageId)),
                    ),
                    ready(),
                    InteractionMode.unary,
                    ModelClientConfiguration(imageSourceReader = reader),
                    componentSources = suppliedComponents(),
                )
            }
        }
    }

    /**
     * A redirect that adds userinfo is rejected without repeating that URI.
     */
    @Test
    fun rejectsARedirectThatAddsUserinfo() {
        val imageId = OpenIdentifier.of("artifact.redirect")
        val reader =
            FakeImageSourceReader { _, _ ->
                ImageSourceResponse(
                    ImmutableBytes.copyOf(pngBytes()),
                    "image/png",
                    "https://user:pass@images.example/photo.png",
                )
            }
        val error =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    prepareInteraction(
                        request(
                            listOf(ImageArtifact.Uri(imageId, UriValue.parse("https://images.example/photo.png")!!)),
                            listOf(message(imageId)),
                        ),
                        ready(),
                        InteractionMode.unary,
                        ModelClientConfiguration(imageSourceReader = reader),
                        componentSources = suppliedComponents(),
                    )
                }
            }
        assertEquals(ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE, error.error.code)
        assertTrue(!error.error.message.contains("user:pass"))
    }

    /**
     * Returns options with a supporting adapter and [handler].
     */
    private fun ready(
        handler: FakeAuthorizationHandler = FakeAuthorizationHandler(OpenIdentifier.of("authorization.api-key")),
    ): InteractionOptions {
        // A failure before authorization can prove the handler was not applied.
        return InteractionOptions(
            components =
                RuntimeComponents(
                    taskProtocolAdapter = supportingAdapter(),
                    authorizationHandlers = listOf(handler),
                ),
        )
    }

    /**
     * Returns an adapter that accepts the call and does not build a body.
     */
    private fun supportingAdapter(): FakeTaskProtocolAdapter {
        // The plan ports match the supplied SDK components. This test does not send.
        return FakeTaskProtocolAdapter(
            supported = true,
            plan =
                ProtocolExecutionPlan(
                    method = "POST",
                    path = "/v1/custom",
                    primaryMediaType = "application/custom",
                    structuredSuffix = null,
                    requestTypeId = OpenIdentifier.of("protocol.request"),
                    successTypeId = OpenIdentifier.of("protocol.response"),
                    errorTypeId = OpenIdentifier.of("protocol.error"),
                    capabilities = emptySet(),
                    bodySigningMode = "none",
                ),
            parsed = ParsedTaskResponse(""),
            failure =
                ModelInteractionError(
                    code = "invalid_response_payload",
                    category = ErrorCategory.invalidRequest,
                    phase = InteractionPhase.decoding,
                    message = "The error payload was not usable.",
                ),
        )
    }

    /**
     * Returns a request whose images are referenced by [messages].
     */
    private fun request(
        artifacts: List<ImageArtifact> = emptyList(),
        messages: List<TextMessage> = listOf(TextMessage(OpenIdentifier.of("message.user"), "hello")),
    ): ModelRequest {
        // The access layer is complete so image reading is reached after planning.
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
        val endpoint = UriValue.parse("https://api.example/v1")!!
        return ModelRequest(target, task, ServiceAccess(endpoint, TestAuthorization))
    }

    /**
     * Returns a message that refers to [imageId].
     */
    private fun message(imageId: OpenIdentifier): TextMessage {
        // One message can name one artifact, so each catalog image has its own turn.
        return TextMessage(OpenIdentifier.of("message.user"), "see", imageId)
    }

    /**
     * Returns a short PNG header that the signature reader recognizes.
     */
    private fun pngBytes(): ByteArray {
        // The eight-byte PNG signature is enough for the media-type fallback.
        return byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }

    /**
     * Authorization used only to make service access complete.
     */
    private object TestAuthorization : Authorization {
        override val kind: OpenIdentifier = OpenIdentifier.of("authorization.api-key")
    }
}
