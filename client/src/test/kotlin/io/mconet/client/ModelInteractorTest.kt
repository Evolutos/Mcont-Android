// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.core.domain.ConversationTask
import io.mconet.core.domain.ModelOutput
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.OutputStatus
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TextMessage
import io.mconet.core.spi.InteractionOptions
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/**
 * Checks that an interactor returns the output of the request it received.
 */
class ModelInteractorTest {
    /**
     * Passes the request and default options through to the implementation.
     */
    @Test
    fun returnsTheOutputForTheSuppliedRequest() {
        val request = request()
        val output = output()
        var seenRequest: ModelRequest? = null
        var seenOptions: InteractionOptions? = null
        val interactor =
            object : ModelInteractor {
                override suspend fun interact(
                    request: ModelRequest,
                    options: InteractionOptions,
                ): ModelOutput {
                    // The double records the call. It does not run the runtime pipeline.
                    seenRequest = request
                    seenOptions = options
                    return output
                }
            }
        val assembled = runBlocking { interactor.interact(request) }

        // The default options are present when the caller omits them. The output is the same instance.
        assertSame(request, seenRequest)
        assertNotNull(seenOptions)
        assertSame(output, assembled)
    }

    /**
     * Returns a request with the required target and task.
     */
    private fun request(): ModelRequest {
        // The task text is only enough to build a request value.
        return ModelRequest(
            ModelTarget(
                serviceId = OpenIdentifier.of("service.vendor"),
                protocolId = OpenIdentifier.of("openai.chat.completions"),
                modelName = "m",
            ),
            ConversationTask(
                TaskDescriptor(OpenIdentifier.of("conversation.generate")),
                listOf(TextMessage(OpenIdentifier.of("message.user"), "hi")),
            ),
        )
    }

    /**
     * Returns an output for [request].
     */
    private fun output(): ModelOutput {
        // Status is stored as given. This test does not map a finish reason.
        return ModelOutput(request().target, OutputStatus.completed, "ok")
    }
}
