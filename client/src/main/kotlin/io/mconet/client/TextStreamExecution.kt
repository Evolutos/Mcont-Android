// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelOutput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.Continuation
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * One server-stream read shared by [events] and [output].
 *
 * The object does not start when it is created and does not own a
 * [kotlinx.coroutines.CoroutineScope]. The first coroutine to collect [events]
 * or call [output] runs [execute] once. A later caller waits for that same
 * result. [execute] receives each text fragment and must not be invoked again.
 *
 * Fragments sit in a buffer of at most [MAX_BUFFERED_FRAGMENTS]. The next
 * unread fragment joins the buffered ones into a single fragment, so [execute]
 * is never suspended by a slow collector. [events] can be collected once.
 * [closed] is read only when the execution is about to start.
 */
internal class TextStreamExecution(
    private val closed: () -> Boolean,
    private val execute: suspend (onText: (String) -> Unit) -> ModelOutput,
) : TextStreamInteraction {
    private val started = AtomicBoolean(false)
    private val collected = AtomicBoolean(false)
    private val result = CompletableDeferred<ModelOutput>()
    private val pending = ArrayDeque<String>()
    private val lock = Any()
    private var waiter: Continuation<String?>? = null
    private var failure: Throwable? = null
    private var succeeded = false
    private var driver: Job? = null

    /**
     * Fragment flow for this read.
     *
     * The first collection starts or joins the single execution. A second
     * collection fails with [ModelInteractionErrorCodes.STREAM_ALREADY_CONSUMED]
     * and does not call [execute].
     */
    override val events: Flow<TextStreamEvent> =
        flow {
            // The flag is per collection. Creating this flow does not read the response.
            if (!collected.compareAndSet(false, true)) {
                throw ModelInteractionException(alreadyCollected())
            }
            coroutineScope {
                // The child is the driver only when no output call won the start flag.
                val reading = launch { drive() }
                try {
                    while (true) {
                        val text = nextFragment() ?: break
                        emit(TextStreamEvent(text))
                    }
                } catch (error: CancellationException) {
                    // The collector and the driver share this cancellation.
                    reading.cancel(publishedCancellation(error))
                    throw publishedCancellation(error)
                }
            }
        }

    /**
     * Returns the output of the single execution.
     *
     * This call starts that execution when collection has not started it.
     * It does not collect [events] and does not call [execute] a second time.
     */
    override suspend fun output(): ModelOutput {
        try {
            // Running here makes this coroutine the driver when it wins the start flag.
            drive()
            return result.await()
        } catch (error: CancellationException) {
            // A waiting output sees the cancellation that stopped the driver.
            driver?.cancel(publishedCancellation(error))
            throw publishedCancellation(error)
        }
    }

    /**
     * Runs [execute] once, or returns when another coroutine already owns it.
     *
     * A closed client fails before [execute]. [CancellationException] is
     * published and rethrown. Any other failure is published for both sides.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun drive() {
        // One winner runs the body. The loser waits on the shared result.
        if (!started.compareAndSet(false, true)) {
            return
        }
        driver = coroutineContext.job
        if (closed()) {
            // The closed check is the last act before a model read. Nothing is sent.
            publishFailure(ModelInteractionException(clientClosed()))
            return
        }
        try {
            val output = execute { text -> offer(text) }
            publishSuccess(output)
        } catch (error: CancellationException) {
            // The caller's cancellation stays a cancellation on both sides.
            publishFailure(error)
            throw error
        } catch (error: Exception) {
            // The model failure is shared. This coroutine then returns to await it.
            publishFailure(error)
        }
    }

    /**
     * Buffers [text] without suspending.
     *
     * Empty text is ignored. When the unread buffer passes
     * [MAX_BUFFERED_FRAGMENTS], those fragments become one fragment. A waiting
     * collector receives the oldest unread fragment.
     */
    private fun offer(text: String) {
        // An empty fragment is not a stream event and does not take a buffer slot.
        if (text.isEmpty()) {
            return
        }
        val waiting: Continuation<String?>?
        val delivered: String?
        synchronized(lock) {
            if (failure != null || succeeded) {
                return
            }
            pending.addLast(text)
            if (pending.size > MAX_BUFFERED_FRAGMENTS) {
                // Joining unread text keeps the producer moving. The collector still sees the characters.
                val joined = StringBuilder()
                for (fragment in pending) {
                    joined.append(fragment)
                }
                pending.clear()
                pending.addLast(joined.toString())
            }
            waiting = waiter
            waiter = null
            delivered = if (waiting == null) null else pending.removeFirst()
        }
        if (waiting != null && delivered != null) {
            waiting.resume(delivered)
        }
    }

    /**
     * Returns the next unread fragment, or null when the read succeeded.
     *
     * Buffered fragments are returned before a stored failure. The caller
     * suspends only when the buffer is empty and [execute] is still running.
     */
    private suspend fun nextFragment(): String? =
        suspendCancellableCoroutine { continuation ->
            val immediate = claim(continuation)
            when (immediate) {
                is String -> continuation.resume(immediate)
                is End -> continuation.resume(null)
                is Failed -> continuation.resumeWithException(immediate.error)
                null ->
                    continuation.invokeOnCancellation { cause ->
                        // A cancelled collector must not stay registered, and the driver stops with it.
                        synchronized(lock) {
                            if (waiter === continuation) {
                                waiter = null
                            }
                        }
                        val cancellation =
                            cause as? CancellationException
                                ?: CancellationException("The text stream was cancelled.", cause)
                        driver?.cancel(publishedCancellation(cancellation))
                    }
            }
        }

    /**
     * Returns a fragment or a terminal signal, or registers [continuation].
     *
     * A null return means [continuation] was stored for a later resume.
     */
    private fun claim(continuation: Continuation<String?>): Any? {
        synchronized(lock) {
            if (pending.isNotEmpty()) {
                return pending.removeFirst()
            }
            val error = failure
            if (error != null) {
                return Failed(error)
            }
            if (succeeded) {
                return End
            }
            // The buffer is empty and the read is still running, so the collector waits.
            waiter = continuation
            return null
        }
    }

    /**
     * Stores [value] and wakes a collector that is waiting for the end.
     */
    private fun publishSuccess(value: ModelOutput) {
        val waiting: Continuation<String?>?
        synchronized(lock) {
            if (failure != null || succeeded) {
                return
            }
            succeeded = true
            waiting = if (pending.isEmpty()) waiter else null
            if (waiting != null) {
                waiter = null
            }
        }
        result.complete(value)
        waiting?.resume(null)
    }

    /**
     * Stores [error] for both the collector and [output].
     *
     * A waiting collector is resumed only after the buffer is empty. Buffered
     * fragments are still delivered first.
     */
    private fun publishFailure(error: Throwable) {
        val waiting: Continuation<String?>?
        synchronized(lock) {
            if (failure != null || succeeded) {
                return
            }
            failure = error
            waiting = if (pending.isEmpty()) waiter else null
            if (waiting != null) {
                waiter = null
            }
        }
        if (error is CancellationException) {
            result.cancel(error)
        } else {
            result.completeExceptionally(error)
        }
        waiting?.resumeWithException(error)
    }

    /**
     * Returns the cancellation stored for this read, or [fallback].
     */
    private fun publishedCancellation(fallback: CancellationException): CancellationException {
        // Both sides rethrow the instance the driver caught when it is a cancellation.
        val stored = synchronized(lock) { failure }
        return stored as? CancellationException ?: fallback
    }
}

/**
 * Marker that the read finished with no further fragments.
 */
private object End

/**
 * Stored failure returned to a collector after the buffer is empty.
 */
private class Failed(
    /** Failure shared with [TextStreamInteraction.output]. */
    val error: Throwable,
)

/**
 * Returns the failure for a client that is closed before the read starts.
 */
private fun clientClosed(): ModelInteractionError {
    // The message does not include the request. No model call has been made.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.CLIENT_CLOSED,
        category = ErrorCategory.invalidRequest,
        phase = InteractionPhase.validation,
        message = "The client is closed and cannot accept a new request.",
    )
}

/**
 * Returns the failure for a second collection of the same stream.
 */
private fun alreadyCollected(): ModelInteractionError {
    // The message does not include fragments or the assembled output.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.STREAM_ALREADY_CONSUMED,
        category = ErrorCategory.invalidRequest,
        phase = InteractionPhase.validation,
        message = "The text stream has already been collected.",
    )
}

/** Maximum unread fragments kept before they are joined into one fragment. */
private const val MAX_BUFFERED_FRAGMENTS: Int = 32
