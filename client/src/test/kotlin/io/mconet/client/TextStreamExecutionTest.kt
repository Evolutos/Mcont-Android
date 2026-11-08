// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Checks that one text stream starts once and buffers unread fragments.
 */
class TextStreamExecutionTest {
    /**
     * Runs the body once when events and output are used together.
     */
    @Test
    fun sharesOneExecutionBetweenEventsAndOutput() {
        val runs = AtomicInteger(0)
        val produced = sampleOutput("ab")
        val interaction =
            TextStreamExecution(closed = { false }) { onText ->
                // Two fragments belong to the single read that output also waits for.
                runs.incrementAndGet()
                onText("a")
                onText("b")
                produced
            }
        val (texts, assembled) =
            runBlocking {
                coroutineScope {
                    val events = async { interaction.events.toList() }
                    val output = async { interaction.output() }
                    events.await().map { event -> event.text } to output.await()
                }
            }

        // Both sides observe that one execution. A second read is not started.
        assertEquals(1, runs.get())
        assertEquals(listOf("a", "b"), texts)
        assertSame(produced, assembled)
    }

    /**
     * Returns output without a collector and joins unread fragments past the cap.
     */
    @Test
    fun outputDoesNotBlockAndJoinsUnreadFragments() {
        val runs = AtomicInteger(0)
        val interaction =
            TextStreamExecution(closed = { false }) { onText ->
                runs.incrementAndGet()
                repeat(BUFFER_LIMIT) { index -> onText(index.toString()) }
                onText("tail")
                sampleOutput("joined")
            }
        val assembled = runBlocking { interaction.output() }
        val texts = runBlocking { interaction.events.toList().map { event -> event.text } }
        val separate =
            TextStreamExecution(closed = { false }) { onText ->
                repeat(BUFFER_LIMIT) { index -> onText(index.toString()) }
                sampleOutput("full")
            }
        val separateTexts = runBlocking { separate.events.toList().map { event -> event.text } }

        // Thirty-two unread fragments stay separate. One more joins all of them, in arrival order.
        assertEquals(1, runs.get())
        assertSame("joined", assembled.text)
        assertEquals(expectedJoinedText(), texts.single())
        assertEquals((0 until BUFFER_LIMIT).map { index -> index.toString() }, separateTexts)
    }

    /**
     * Rejects a second collection without starting another execution.
     */
    @Test
    fun rejectsASecondCollection() {
        val runs = AtomicInteger(0)
        val interaction =
            TextStreamExecution(closed = { false }) { onText ->
                runs.incrementAndGet()
                onText("once")
                sampleOutput("done")
            }
        runBlocking { interaction.events.toList() }
        val failure =
            assertFailsWith<ModelInteractionException> {
                runBlocking { interaction.events.toList() }
            }

        // The second collection does not call the body again.
        assertEquals(1, runs.get())
        assertEquals(ModelInteractionErrorCodes.STREAM_ALREADY_CONSUMED, failure.error.code)
        assertEquals(ErrorCategory.invalidRequest, failure.error.category)
        assertEquals(InteractionPhase.validation, failure.error.phase)
        assertEquals("The text stream has already been collected.", failure.error.message)
    }

    /**
     * Fails closed before the body runs.
     */
    @Test
    fun closedClientDoesNotExecute() {
        val runs = AtomicInteger(0)
        val interaction =
            TextStreamExecution(closed = { true }) {
                runs.incrementAndGet()
                sampleOutput("hidden")
            }
        val fromOutput =
            assertFailsWith<ModelInteractionException> {
                runBlocking { interaction.output() }
            }
        val fromEvents =
            assertFailsWith<ModelInteractionException> {
                runBlocking { interaction.events.toList() }
            }
        val secondCollection =
            assertFailsWith<ModelInteractionException> {
                runBlocking { interaction.events.toList() }
            }

        // Neither entry sends. The first collection still reports that the client is closed.
        assertEquals(0, runs.get())
        assertEquals(ModelInteractionErrorCodes.CLIENT_CLOSED, fromOutput.error.code)
        assertEquals(ErrorCategory.invalidRequest, fromOutput.error.category)
        assertEquals(InteractionPhase.validation, fromOutput.error.phase)
        assertEquals("The client is closed and cannot accept a new request.", fromOutput.error.message)
        assertSame(fromOutput.error, fromEvents.error)
        assertEquals(ModelInteractionErrorCodes.STREAM_ALREADY_CONSUMED, secondCollection.error.code)
    }

    /**
     * Gives events and output the same body failure.
     */
    @Test
    fun sharesOneFailure() {
        val failure =
            ModelInteractionException(
                ModelInteractionError(
                    code = "stream_service_error",
                    category = ErrorCategory.modelService,
                    phase = InteractionPhase.transport,
                    message = "The stream failed.",
                ),
            )
        val interaction =
            TextStreamExecution(closed = { false }) { onText ->
                onText("partial")
                throw failure
            }
        val (eventsError, outputError) =
            runBlocking {
                coroutineScope {
                    val events = async { runCatching { interaction.events.toList() } }
                    val output = async { runCatching { interaction.output() } }
                    events.await().exceptionOrNull() to output.await().exceptionOrNull()
                }
            }

        // Fragments already buffered do not replace the shared failure.
        assertSame(failure, eventsError)
        assertSame(failure, outputError)
    }

    /**
     * Cancels the body and both waiters with one cancellation.
     */
    @Test
    fun cancellationReachesOutputAndEvents() {
        val started = CompletableDeferred<Unit>()
        val bodyCancelled = AtomicBoolean(false)
        val interaction =
            TextStreamExecution(closed = { false }) {
                suspendCancellableCoroutine<ModelOutput> { continuation ->
                    // The body waits until the driving coroutine is cancelled.
                    started.complete(Unit)
                    continuation.invokeOnCancellation { bodyCancelled.set(true) }
                }
            }
        val (outputError, eventsError) =
            runBlocking {
                coroutineScope {
                    val driving = launch { interaction.output() }
                    started.await()
                    val waiting = async { runCatching { interaction.output() } }
                    val events = async { runCatching { interaction.events.toList() } }
                    yield()
                    driving.cancel()
                    driving.join()
                    waiting.await().exceptionOrNull() to events.await().exceptionOrNull()
                }
            }

        // Both sides stay on cancellation. The suspended body is cancelled with that read.
        assertIs<CancellationException>(outputError)
        assertIs<CancellationException>(eventsError)
        assertTrue(bodyCancelled.get())
    }

    /**
     * Drops an empty fragment so it does not take a buffer slot.
     */
    @Test
    fun ignoresEmptyFragments() {
        val interaction =
            TextStreamExecution(closed = { false }) { onText ->
                onText("")
                onText("kept")
                sampleOutput("kept")
            }
        val texts = runBlocking { interaction.events.toList().map { event -> event.text } }

        // Only the non-empty fragment is visible.
        assertEquals(listOf("kept"), texts)
    }

    /**
     * Returns the thirty-three unread fragments joined in arrival order.
     */
    private fun expectedJoinedText(): String {
        // The extra fragment is what forces the unread buffer to collapse.
        val joined = StringBuilder()
        repeat(BUFFER_LIMIT) { index -> joined.append(index) }
        joined.append("tail")
        return joined.toString()
    }

    /**
     * Returns one assembled output for the tests.
     */
    private fun sampleOutput(text: String): ModelOutput {
        // The target is only present so the output can be constructed.
        return ModelOutput(
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "m",
            ),
            OutputStatus.completed,
            text,
        )
    }
}

/** Buffer size used to force one join of unread fragments. */
private const val BUFFER_LIMIT: Int = 32
