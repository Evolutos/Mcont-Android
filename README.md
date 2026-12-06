# Mconet Kotlin SDK

Protocol-driven Kotlin/JVM SDK for LLM interaction. Requests target a service, protocol, and model. Integrate additional LLM providers into the shared runtime with custom protocol adapters and supporting components. Includes OpenAI-compatible Chat Completions with Flow-based text streaming, function calling, and image inputs.

## Features and scope

- `ModelTarget` identifies the service, protocol, and model. `ServiceAccess` supplies the base URL and authorization.
- The built-in OpenAI-compatible Chat Completions integration supports non-streaming chat, server-streamed text, function calling, and image inputs. Image and tool support depends on the selected model and provider.
- Custom providers can reuse the same runtime with their own protocol adapter, codecs, transport, and authorization components. The current runtime supports unary and server-streaming calls with `bodySigningMode = "none"`.
- The SDK targets Kotlin/JVM and builds with a JDK 17 toolchain. Protocol integrations, the Ktor HTTP transport, and client assembly live in separate modules.

## Use the SDK from source

Install JDK 17 and make it available to Gradle. The following steps create a separate Kotlin/JVM consumer project that resolves the SDK from your local checkout. The first build may download Gradle and dependencies. All sample requests can run locally. From the SDK repository root, create the consumer's source directory.

```bash
mkdir -p ../sdk-consumer/src/main/kotlin
```

After saving the files below, your workspace will have this layout.

```text
workspace/
├── mconet-kotlin-sdk/
└── sdk-consumer/
    ├── settings.gradle.kts
    ├── build.gradle.kts
    └── src/main/kotlin/
        ├── Chat.kt
        └── CustomProtocol.kt
```

Create `sdk-consumer/settings.gradle.kts`. Adjust the `includeBuild` path to match the directory name of your SDK checkout.

```kotlin
rootProject.name = "sdk-consumer"

includeBuild("../mconet-kotlin-sdk") {
    dependencySubstitution {
        substitute(module("io.mconet:mconet-client")).using(project(":client"))
        substitute(module("io.mconet:mconet-authorization-standard"))
            .using(project(":authorization:standard"))
        substitute(module("io.mconet:mconet-codec-json")).using(project(":codec:json"))
        substitute(module("io.mconet:mconet-transport-ktor")).using(project(":transport:ktor"))
    }
}
```

Create `sdk-consumer/build.gradle.kts`. The examples use the client, standard authorization, and JSON codec modules. The Ktor transport dependency is available for the HTTP variant of the custom protocol. Check the SDK's Kotlin and snapshot versions in [the version catalog](gradle/libs.versions.toml) and [Gradle properties](gradle.properties).

```kotlin
plugins {
    kotlin("jvm") version "2.4.21"
    application
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("io.mconet:mconet-client:0.1.0-SNAPSHOT")
    implementation("io.mconet:mconet-authorization-standard:0.1.0-SNAPSHOT")
    implementation("io.mconet:mconet-codec-json:0.1.0-SNAPSHOT")
    implementation("io.mconet:mconet-transport-ktor:0.1.0-SNAPSHOT")
}

application {
    mainClass.set(providers.gradleProperty("exampleMain").orElse("ChatKt"))
}
```

## OpenAI-compatible chat

Save this example as `sdk-consumer/src/main/kotlin/Chat.kt`. The default uses an injected local transport with fixed protocol responses. It exercises the built-in Chat Completions adapter and needs no provider credentials. Add `--live` after the mode to use the preset's HTTP transport.

```kotlin
import io.mconet.authorization.standard.BearerAuthorization
import io.mconet.authorization.standard.NoAuthorization
import io.mconet.authorization.standard.fixedCredential
import io.mconet.client.ConversationImage
import io.mconet.client.ConversationMessage
import io.mconet.client.ConversationRequestInput
import io.mconet.client.ExecutableConversationTool
import io.mconet.client.interactWithText
import io.mconet.client.interactWithTools
import io.mconet.client.openAiCompatibleClient
import io.mconet.client.streamText
import io.mconet.codec.json.JsonSuccessPayloadDecoder
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.SecretValue
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.Monitor
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.StreamingByteTransport
import io.mconet.core.spi.StreamingTransportResponse
import io.mconet.core.spi.Transport
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

/** Runs one chat example selected by the command-line argument. */
fun main(args: Array<String>) = runBlocking {
    // Select the service and model independently of the wire protocol.
    val mode = args.firstOrNull() ?: "text"
    val live = "--live" in args
    val target = ModelTarget(
        serviceId = OpenIdentifier.of("service.example"),
        protocolId = OpenIdentifier.of("openai.chat.completions"),
        modelName = if (live) {
            requireNotNull(System.getenv("MCONET_MODEL")) { "Set MCONET_MODEL." }
        } else {
            "fixture-model"
        },
    )
    val access = if (live) {
        ServiceAccess(
            endpoint = UriValue.absolute(
                System.getenv("MCONET_ENDPOINT") ?: "https://api.openai.com/v1",
            ),
            authorization = BearerAuthorization(
                fixedCredential(SecretValue.of(
                    requireNotNull(System.getenv("MCONET_API_KEY")) { "Set MCONET_API_KEY." },
                )),
            ),
        )
    } else {
        ServiceAccess(UriValue.absolute("https://example.invalid/v1"), NoAuthorization)
    }

    // Keep the example input and the per-call observer separate from client defaults.
    val prompt = when (mode) {
        "image" -> "Briefly describe this image."
        "tools" -> "Use the inventory function to check inventory."
        else -> "Explain protocol adapters in one sentence."
    }
    val images = if (mode == "image") {
        val uri = if (live) {
            requireNotNull(System.getenv("MCONET_IMAGE_URL")) { "Set MCONET_IMAGE_URL." }
        } else {
            "data:image/png;base64," +
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO++Z3cAAAAASUVORK5CYII="
        }
        listOf(ConversationImage(uri = uri))
    } else {
        emptyList()
    }
    val input = ConversationRequestInput(
        target = target,
        messages = listOf(
            ConversationMessage(role = "system", text = "Answer briefly."),
            ConversationMessage(role = "user", text = prompt, images = images),
        ),
    )
    val options = InteractionOptions(
        monitor = Monitor { event -> System.err.println(event.name) },
    )
    val components = RuntimeComponents(transport = if (live) null else ChatFixtureTransport())
    val client = openAiCompatibleClient(target, access, ModelClientConfiguration(components = components))

    try {
        // Each branch uses the same client and lets the caller's coroutine own the call.
        when (mode) {
            "text", "image" -> println(interactWithText(client, input, options).text)
            "stream" -> {
                val stream = streamText(client, input, options)
                stream.events.collect { event -> print(event.text) }
                println()
                System.err.println("status=${stream.output().status.value}")
            }
            "tools" -> {
                val inventory = ExecutableConversationTool(
                    name = OpenIdentifier.of("lookup_inventory"),
                    parameters = JsonValue.ObjectValue.of(
                        listOf("type" to JsonValue.StringValue("object")),
                    ),
                    description = "Return the sample inventory count.",
                ) { _ -> """{"in_stock":12}""" }
                val output = interactWithTools(client, input, listOf(inventory), options)
                println(output.text)
                System.err.println("status=${output.status.value}")
            }
            else -> error("Use text, stream, image, or tools.")
        }
    } catch (failure: ModelInteractionException) {
        // Report the stable error fields without printing the request or credentials.
        System.err.println(
            "code=${failure.error.code} category=${failure.error.category.value} " +
                "phase=${failure.error.phase.value}",
        )
        throw failure
    } finally {
        // Always close the network transport owned by the preset client.
        client.close()
    }
}

/** Responds to the built-in Chat Completions adapter without opening a socket. */
private class ChatFixtureTransport : Transport, StreamingByteTransport {
    override val descriptor = ComponentDescriptor(
        name = "chat-fixture-transport",
        version = "1.0.0",
        capabilities = setOf(OpenIdentifier.of("server_stream")),
        source = ComponentDescriptor.APPLICATION,
    )

    /** Checks the outgoing chat request and returns the matching fixture. */
    override suspend fun send(request: TransportRequest, context: TransportContext): TransportResponse {
        val body = readChatRequest(request)
        val messages = (body["messages"] as JsonValue.ArrayValue).values
        val last = messages.last() as JsonValue.ObjectValue
        val content = last["content"]
        val reply = when {
            last["role"] == JsonValue.StringValue("tool") -> {
                check(content == JsonValue.StringValue("""{"in_stock":12}"""))
                """{"role":"assistant","content":"Inventory: 12."}"""
            }
            body["tools"] is JsonValue.ArrayValue -> {
                """{"role":"assistant","content":null,"tool_calls":[
                    {"id":"call_inventory","type":"function",
                     "function":{"name":"lookup_inventory","arguments":"{}"}}
                ]}"""
            }
            content is JsonValue.ArrayValue -> {
                check(content.values.any { part ->
                    (part as? JsonValue.ObjectValue)?.get("type") == JsonValue.StringValue("image_url")
                })
                """{"role":"assistant","content":"Image input received."}"""
            }
            else -> """{"role":"assistant","content":"Protocol adapters map requests and responses."}"""
        }
        val finishReason = if (reply.contains("tool_calls")) "tool_calls" else "stop"
        val response = """{"id":"fixture","model":"fixture-model","choices":[
            {"index":0,"message":$reply,"finish_reason":"$finishReason"}
        ]}"""
        return TransportResponse(
            responseMetadata("application/json"),
            ImmutableBytes.copyOf(response.encodeToByteArray()),
        )
    }

    /** Returns two SSE chunks followed by the end marker. */
    override suspend fun open(
        request: TransportRequest,
        context: TransportContext,
    ): StreamingTransportResponse {
        check(readChatRequest(request)["stream"] == JsonValue.BooleanValue(true))
        val first = """data: {"id":"fixture","model":"fixture-model","choices":[
            {"index":0,"delta":{"content":"Streaming "}}]}""".replace("\n", "")
        val second = """data: {"choices":[
            {"index":0,"delta":{"content":"works."},"finish_reason":"stop"}]}""".replace("\n", "")
        return StreamingTransportResponse(
            responseMetadata("text/event-stream"),
            flowOf(
                ImmutableBytes.copyOf("$first\n\n".encodeToByteArray()),
                ImmutableBytes.copyOf("$second\n\ndata: [DONE]\n\n".encodeToByteArray()),
            ),
        )
    }

    /** Validates the HTTP operation and decodes the JSON request for assertions. */
    private suspend fun readChatRequest(request: TransportRequest): JsonValue.ObjectValue {
        check(request.method == "POST")
        check(request.url.value == "https://example.invalid/v1/chat/completions")
        val body = JsonSuccessPayloadDecoder().decode(request.body).value as JsonValue.ObjectValue
        check(body["model"] == JsonValue.StringValue("fixture-model"))
        return body
    }

    /** Describes a successful response with the requested media type. */
    private fun responseMetadata(mediaType: String): TransportResponseMetadata =
        TransportResponseMetadata(
            outcome = TransportOutcome.success,
            statusCode = 200,
            headers = listOf(HeaderField.of("Content-Type", mediaType)),
        )
}
```

Run these commands from the SDK checkout. Each mode prints the result of its local fixture. The tools fixture requests the registered function and checks that the next request includes its result.

```bash
./gradlew -p ../sdk-consumer run --args=text
./gradlew -p ../sdk-consumer run --args=stream
./gradlew -p ../sdk-consumer run --args=image
./gradlew -p ../sdk-consumer run --args=tools
```

To try a real provider, set `MCONET_API_KEY` and `MCONET_MODEL` in your environment and pass `--args='text --live'` to the same Gradle task. For an alternative provider, set `MCONET_ENDPOINT` to its API base URL. The adapter appends `/chat/completions`. For live image mode, also set `MCONET_IMAGE_URL` and select an image-capable model. For live tools mode, select a model with function calling.

| API | Behavior |
| --- | --- |
| `interactWithText(client, input)` | Returns one `ModelOutput`. Read `text`, `status`, `finishReason`, `usage`, `artifacts`, or `assistantToolTurns` as needed. |
| `streamText(client, input)` | Starts when you first collect `events` or call `output()`. Both share one execution. Collect the event flow once and use `output()` to retrieve the complete result. |
| `ConversationImage` | Attach up to one image per message. Pass a `uri` or supply both `mediaType` and `bytes = ImmutableBytes.copyOf(imageBytes)`. The built-in HTTP(S) image reader fetches images without sending model-service credentials. |
| `interactWithTools(client, input, tools)` | Uses the declarations and executable functions supplied in `tools`. Each function receives the model's raw argument text. Validate it before using it as input to application logic. The helper continues when the result status is `requires_action`, exactly one assistant tool turn is present, and every call names a registered tool. It makes at most four model calls, and the final response may still request tools. |
| `client.interact(request, options)` | Accepts a `ModelRequest` directly. Use `conversationRequest(input)` to build one from conversation input. Use `ConversationRequestInput.tools` if you want to declare tools and handle the returned calls yourself. |

Choose `BearerAuthorization`, `ApiKeyHeaderAuthorization`, or explicit `NoAuthorization` according to the service. Use `credentialSource { … }` for a suspending credential lookup that returns a `SecretValue` when authorization runs. Operations propagate coroutine cancellation. Set `InteractionOptions.deadline` to an absolute deadline, and read `ModelInteractionException.error` for structured SDK failures.

## Custom protocols and component injection

Implement `TaskProtocolAdapter` when a service uses its own request or response format. The adapter declares supported targets, tasks, and modes, builds the execution plan and payload, and interprets successful and failed responses. The runtime validates the plan, invokes the configured codecs, authorization handler, and transport, and assembles the result.

Save the following as `sdk-consumer/src/main/kotlin/CustomProtocol.kt`. It defines the `example.chat.v1` protocol, sends `model` and `prompt` to `POST /generate`, and reads the JSON `answer` field. It uses the built-in JSON codecs and `NoAuthorizationHandler`. An in-memory transport lets you verify both injection scopes offline.

```kotlin
import io.mconet.authorization.standard.NoAuthorization
import io.mconet.authorization.standard.NoAuthorizationHandler
import io.mconet.client.ConversationMessage
import io.mconet.client.ConversationRequestInput
import io.mconet.client.conversationRequest
import io.mconet.client.modelClient
import io.mconet.codec.json.JsonErrorPayloadDecoder
import io.mconet.codec.json.JsonPayloadEncoder
import io.mconet.codec.json.JsonSuccessPayloadDecoder
import io.mconet.core.domain.CompatibilityPolicy
import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.HeaderField
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionMode
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelRequest
import io.mconet.core.domain.ModelTarget
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.domain.ProcessingResult
import io.mconet.core.domain.ServiceAccess
import io.mconet.core.domain.TaskDescriptor
import io.mconet.core.domain.TransportOutcome
import io.mconet.core.domain.UriValue
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.InteractionOptions
import io.mconet.core.spi.ModelClientConfiguration
import io.mconet.core.spi.ParsedTaskResponse
import io.mconet.core.spi.ProtocolExecutionPlan
import io.mconet.core.spi.ProtocolRequestPlan
import io.mconet.core.spi.RuntimeComponents
import io.mconet.core.spi.TaskProtocolAdapter
import io.mconet.core.spi.Transport
import io.mconet.core.spi.TransportContext
import io.mconet.core.spi.TransportRequest
import io.mconet.core.spi.TransportResponse
import io.mconet.core.spi.TransportResponseMetadata
import kotlinx.coroutines.runBlocking

/** Adapts a single text prompt to the example service's JSON protocol. */
private class ExampleChatAdapter : TaskProtocolAdapter {
    override val descriptor = ComponentDescriptor(
        name = "example-chat",
        version = "1.0.0",
        capabilities = emptySet(),
        source = ComponentDescriptor.APPLICATION,
    )

    /** Matches the explicit service and protocol for a unary conversation. */
    override fun supports(
        target: ModelTarget,
        task: TaskDescriptor,
        mode: InteractionMode,
    ): Boolean =
        target.serviceId.value == "service.example" &&
            target.protocolId.value == "example.chat.v1" &&
            task.type.value == "conversation.generate" &&
            mode == InteractionMode.unary

    /** Plans the endpoint and the three ports consumed by the JSON codecs. */
    override fun preparePlan(
        request: ModelRequest,
        mode: InteractionMode,
        policy: CompatibilityPolicy,
    ): ProcessingResult<ProtocolExecutionPlan> {
        // All three ports use the generic JSON representation in this protocol.
        val jsonType = OpenIdentifier.of("json.value")
        return ProcessingResult.Success(
            ProtocolExecutionPlan(
                method = "POST",
                path = "/generate",
                primaryMediaType = "application/json",
                structuredSuffix = "json",
                requestTypeId = jsonType,
                successTypeId = jsonType,
                errorTypeId = jsonType,
                capabilities = setOf(OpenIdentifier.of("codec.json.encode")),
                bodySigningMode = "none",
            ),
        )
    }

    /** Maps exactly one text-only user message to the provider payload. */
    override fun buildRequest(
        request: ModelRequest,
        plan: ProtocolExecutionPlan,
    ): ProcessingResult<ProtocolRequestPlan> {
        // Fail explicitly when the request uses features outside this sample protocol.
        val message = request.task.messages.singleOrNull()
        if (message == null || message.role.value != "message.user" ||
            request.task.artifacts.isNotEmpty() || request.task.tools.isNotEmpty()
        ) {
            return ProcessingResult.Failure(
                ModelInteractionError(
                    code = "example.invalid_prompt",
                    category = ErrorCategory.invalidRequest,
                    phase = InteractionPhase.planning,
                    message = "The example service expects one text-only user message.",
                ),
            )
        }
        val body = JsonValue.ObjectValue.of(
            listOf(
                "model" to JsonValue.StringValue(request.target.modelName),
                "prompt" to JsonValue.StringValue(message.text),
            ),
        )
        return ProcessingResult.Success(
            ProtocolRequestPlan(ErasedRuntimeValue(plan.requestTypeId, body), plan),
        )
    }

    /** Validates the response shape and returns normalized text. */
    override fun parseResponse(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ProcessingResult<ParsedTaskResponse> {
        // Decode the provider field without assuming an OpenAI response shape.
        val body = payload.value as? JsonValue.ObjectValue
        val answer = body?.get("answer") as? JsonValue.StringValue
        return if (answer == null) {
            ProcessingResult.Failure(
                ModelInteractionError(
                    code = "example.missing_answer",
                    category = ErrorCategory.protocol,
                    phase = InteractionPhase.responseParsing,
                    message = "The example response is missing a string answer.",
                ),
            )
        } else {
            ProcessingResult.Success(
                ParsedTaskResponse(answer.value, finishReason = OpenIdentifier.of("stop")),
            )
        }
    }

    /** Normalizes a service error without exposing the response body. */
    override fun parseError(
        payload: ErasedRuntimeValue,
        metadata: TransportResponseMetadata,
    ): ModelInteractionError =
        ModelInteractionError(
            code = "example.service_error",
            category = ErrorCategory.modelService,
            phase = InteractionPhase.responseParsing,
            message = "The example service returned HTTP ${metadata.statusCode ?: "unknown"}.",
        )
}

/** Serves a local JSON fixture through the SDK transport contract. */
private class LocalExampleTransport(private val responseJson: String) : Transport {
    override val descriptor = ComponentDescriptor(
        name = "example-local-transport",
        version = "1.0.0",
        capabilities = emptySet(),
        source = ComponentDescriptor.APPLICATION,
    )

    /** Checks the request and returns a response without opening a socket. */
    override suspend fun send(
        request: TransportRequest,
        context: TransportContext,
    ): TransportResponse {
        // Check the resolved URL and encoded fields independently of the response fixture.
        check(request.method == "POST")
        check(request.url.value == "https://example.invalid/v1/generate")
        val payload = JsonSuccessPayloadDecoder().decode(request.body).value as JsonValue.ObjectValue
        check(payload["model"] == JsonValue.StringValue("example-model"))
        check(payload["prompt"] == JsonValue.StringValue("Hello"))
        return TransportResponse(
            TransportResponseMetadata(
                outcome = TransportOutcome.success,
                statusCode = 200,
                headers = listOf(HeaderField.of("Content-Type", "application/json")),
            ),
            ImmutableBytes.copyOf(responseJson.encodeToByteArray()),
        )
    }
}

/** Runs one custom protocol through both client-level and per-call injection. */
fun main() = runBlocking {
    // Install the provider adapter and each required slot on the client.
    val target = ModelTarget(
        OpenIdentifier.of("service.example"),
        OpenIdentifier.of("example.chat.v1"),
        "example-model",
    )
    val client = modelClient(
        ModelClientConfiguration(
            defaultServiceAccess = ServiceAccess(
                endpoint = UriValue.absolute("https://example.invalid/v1"),
                authorization = NoAuthorization,
            ),
            components = RuntimeComponents(
                taskProtocolAdapter = ExampleChatAdapter(),
                payloadEncoder = JsonPayloadEncoder(),
                successPayloadDecoder = JsonSuccessPayloadDecoder(),
                errorPayloadDecoder = JsonErrorPayloadDecoder(),
                transport = LocalExampleTransport("""{"answer":"client default"}"""),
                authorizationHandlers = listOf(NoAuthorizationHandler()),
            ),
        ),
    )
    val request = conversationRequest(
        ConversationRequestInput(
            target,
            listOf(ConversationMessage(role = "user", text = "Hello")),
        ),
    )

    try {
        // Change only the transport for one request and check the next call uses the default again.
        val first = client.interact(request)
        val second = client.interact(
            request,
            InteractionOptions(
                components = RuntimeComponents(
                    transport = LocalExampleTransport("""{"answer":"per-call override"}"""),
                ),
            ),
        )
        val third = client.interact(request)
        val outputs = listOf(first.text, second.text, third.text)
        check(outputs == listOf("client default", "per-call override", "client default"))
        outputs.forEach(::println)
    } finally {
        // The in-memory transports own no external resource.
        client.close()
    }
}
```

```bash
./gradlew -p ../sdk-consumer -PexampleMain=CustomProtocolKt run
```

The three calls print `client default`, `per-call override`, and `client default`. To connect an HTTP service that implements this contract, use `io.mconet.transport.ktor.KtorHttpTransport()` in the client configuration, set the service's base URL and authorization, and call `close()` on that transport when the application finishes with it.

For a custom streaming protocol, extend the adapter to accept `InteractionMode.serverStream` and produce the appropriate request and execution plan. Add a `ServerStreamReader` to turn frames into text events and the final payload expected by the adapter. Use a `StreamingByteTransport` for incremental reads.

### Injection rules

| Use case | Configuration |
| --- | --- |
| Replace a component in the Chat Completions preset | Pass `ModelClientConfiguration(components = RuntimeComponents(…))` to `openAiCompatibleClient`. Unspecified slots retain their preset values. Pass the default target and service access as factory arguments. |
| Use a custom protocol across calls | Pass the adapter, matching codecs, transport, and authorization handlers in `ModelClientConfiguration.components` to `modelClient`. Supply service access in the client configuration or in the request. |
| Override a component for one call | Pass `InteractionOptions(components = RuntimeComponents(…))`. Each supplied slot takes precedence for that call. To switch protocols, set the request target and provide the appropriate adapter and any required companion components. |
| Select an adapter per target | Install a `ModelIntegrationResolver` on a client created with `modelClient`. Its `resolve` method receives the target, task, and mode and returns the adapter. Keep the direct `taskProtocolAdapter` slot unset so the resolver is used. Supply matching codecs per call if the adapters use different ports. |
| Override service access | Use `ModelRequest.serviceAccess` or `InteractionOptions.serviceAccessOverride`. With the built-in resolver, the public client checks the per-call override, request access, and client default in that order for each field. When switching providers, supply the new endpoint and its authorization together. |

Match the plan's `requestTypeId` to the encoder's request port. Match `successTypeId` and `errorTypeId` to the corresponding decoders' response ports. Required plan capabilities must be declared by the selected codecs or transport. The runtime rejects incompatible components before sending the request.

The runtime checks a directly supplied adapter from the call first, then from the client. If the chosen adapter rejects the target, task, or mode, the call fails before sending. Resolver selection is available when both direct slots are unset, with the call resolver taking precedence over the client resolver.

An explicit `authorizationHandlers = emptyList()` replaces the lower-priority handler list with an empty list. Under default handler resolution, every request needs one matching handler, including requests using `NoAuthorization`.

`ModelClient.close()` is suspending and rejects subsequent calls. The Chat Completions preset closes the transport it creates. The application owns any transport, engine, or image reader it supplies.

## Development checks

Run these commands from the SDK checkout.

```bash
./gradlew checkDependencyDirection
./gradlew ktlintCheck detekt
./gradlew test
./gradlew jar
```

Run `./gradlew apiCheck` separately to compare the public client ABI with the committed baseline. The current baseline predates the public chat APIs documented above, so the check reports differences. Review that diff before updating the baseline.
